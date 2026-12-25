/*
 * 语言: Java 17 · 文件: ConsumptionGuard.java · 运行时: Spring 单例 · 靶: LLM10 无界消费
 * 五层消费闸的服务端实现（第 2/3 层）：IP 限流（内存计数）+ 每日预算熔断
 * v1 不引 Redis——重启清零是可接受损失（熔断线设保守值），别为计数器引入基础设施
 */
package com.promptforge.guard;

import com.promptforge.config.ForgeProperties;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class ConsumptionGuard {

    private final ForgeProperties props;

    /** 每 IP 每小时窗口计数：ip -> (windowStartHour, count) */
    private final Map<String, WindowCount> perIp = new ConcurrentHashMap<>();

    /** 每日 LLM 调用预算（粗粒度：一次 forge 记 rounds×2 次预估调用） */
    private final AtomicLong dailyCalls = new AtomicLong();
    private volatile LocalDate budgetDay = LocalDate.now();

    public ConsumptionGuard(ForgeProperties props) {
        this.props = props;
    }

    /** @throws GuardRejectException 限流/熔断拒绝 */
    public void tryAcquire(String clientIp, int estimatedLlmCalls) {
        rollDayIfNeed();
        long used = dailyCalls.addAndGet(estimatedLlmCalls);
        if (used > props.getDailyBudgetCalls()) {
            dailyCalls.addAndGet(-estimatedLlmCalls); // 熔断后不占预算
            throw new GuardRejectException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "全站每日预算熔断（" + props.getDailyBudgetCalls() + " 次调用/日），引擎维护中");
        }
        WindowCount wc = perIp.computeIfAbsent(clientIp, k -> new WindowCount());
        if (wc.hour != currentHour()) {
            wc.hour = currentHour();
            wc.count.set(0);
        }
        if (wc.count.incrementAndGet() > props.getRateLimitPerIp()) {
            dailyCalls.addAndGet(-estimatedLlmCalls);
            throw new GuardRejectException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "该 IP 每小时限 " + props.getRateLimitPerIp() + " 次，请稍后再试");
        }

    }

    /** forge 中途失败时退还预估额度（熔断不该惩罚失败的请求） */
    public void refund(int estimatedLlmCalls) {
        dailyCalls.addAndGet(-Math.min(estimatedLlmCalls, dailyCalls.get()));
    }

    public long todayCalls() {
        rollDayIfNeed();
        return dailyCalls.get();
    }

    private void rollDayIfNeed() {
        LocalDate today = LocalDate.now();
        if (!today.equals(budgetDay)) {
            budgetDay = today;
            dailyCalls.set(0);
            perIp.clear();
        }
    }

    private static int currentHour() {
        return java.time.LocalTime.now().getHour();
    }

    private static final class WindowCount {
        volatile int hour = currentHour();
        final AtomicInteger count = new AtomicInteger();
    }
}
