/*
 * 语言: Java 17 · 文件: ForgeController.java · 运行时: Spring MVC · 靶: REST 入口
 * POST /forge/run：烂 prompt 进 → 轮次报告出
 */
package com.promptforge.web;

import com.promptforge.config.ForgeProperties;
import com.promptforge.core.ForgeOrchestrator;
import com.promptforge.guard.ConsumptionGuard;
import com.promptforge.guard.GuardRejectException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/forge")
public class ForgeController {

    private final ForgeOrchestrator orchestrator;
    private final ConsumptionGuard guard;
    private final ForgeProperties props;

    public ForgeController(ForgeOrchestrator orchestrator, ConsumptionGuard guard, ForgeProperties props) {
        this.orchestrator = orchestrator;
        this.guard = guard;
        this.props = props;
    }

    @PostMapping("/run")
    public ForgeReport run(@RequestBody RunRequest request, HttpServletRequest http) {
        if (request == null || request.prompt() == null || request.prompt().isBlank()) {
            throw new IllegalArgumentException("prompt 不能为空");
        }
        if (request.prompt().length() > props.getMaxInputChars()) {
            throw new IllegalArgumentException("输入超过 " + props.getMaxInputChars() + " 字上限");
        }
        // LLM10 五层闸：预估调用数取「至少完整跑一轮」的最小需求 3
        // （基线评估 + 优化 + 评估）。用最坏情况 maxRounds*2+1 会把低预算配置直接打死，
        // 拒收语义错误——预算不足应表现为跑批中途正常停止，而非入口 503
        int estimated = 3;
        guard.tryAcquire(clientIp(http), estimated);
        try {
            return orchestrator.forge(request.prompt());
        } catch (RuntimeException e) {
            guard.refund(estimated);
            throw e;
        }
    }

    private static String clientIp(HttpServletRequest http) {
        String xff = http.getHeader("X-Forwarded-For");
        return xff != null && !xff.isBlank() ? xff.split(",")[0].trim() : http.getRemoteAddr();
    }

    /** 消费闸拒绝：状态码由异常类型携带，不匹配消息文本 */
    @ExceptionHandler(GuardRejectException.class)
    public ResponseEntity<Map<String, String>> handleGuard(GuardRejectException e) {
        return ResponseEntity.status(e.status()).body(Map.of("error", e.getMessage()));
    }

    /** 入参错误一律 400 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", e.getMessage() == null ? "非法请求" : e.getMessage()));
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "ok", "service", "prompt-forge");
    }

    public record RunRequest(String prompt) {
    }
}
