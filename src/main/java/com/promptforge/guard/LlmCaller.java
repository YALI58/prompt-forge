/*
 * 语言: Java 17 · 文件: LlmCaller.java · 运行时: Spring 单例包装 ChatClient · 靶: LLM10/重试风暴
 * 所有 LLM 调用的唯一通道：60s 超时（Future.get 硬顶，不依赖底层 client 配置）
 * + 失败指数退避重试×2 + 仍败抛 LlmCallException（上层标"引擎失灵"终止，绝不无限重试）
 * 温度分账在这里统一执行：评估 0.3 / 改写 0.7
 */
package com.promptforge.guard;

import com.promptforge.config.ForgeProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class LlmCaller {

    private final ChatClient chatClient;
    private final ForgeProperties props;

    public LlmCaller(ChatClient.Builder builder, ForgeProperties props) {
        this.chatClient = builder.build();
        this.props = props;
    }

    /**
     * @param temperature 本次调用温度（覆盖 yaml 默认）
     */
    public String call(String system, String user, double temperature) {
        Exception last = null;
        for (int attempt = 0; attempt <= props.getLlmRetry(); attempt++) {
            try {
                CompletableFuture<String> future = CompletableFuture.supplyAsync(
                        () -> {
                            // 显式 Builder 变量：自引用泛型在链式内联处推断失败
                            OpenAiChatOptions.Builder ob = OpenAiChatOptions.builder().temperature(temperature);
                            return chatClient.prompt()
                                    .system(system)
                                    .user(user)
                                    .options(ob)
                                    .call()
                                    .content();
                        });
                return future.get(props.getLlmTimeoutMs(), TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                last = e;
                long backoff = (long) Math.pow(2, attempt) * 1000L;
                log.warn("[LLM] 第 {} 次调用失败（{}），{}ms 后退避重试", attempt + 1, e.getMessage(), backoff);
                if (attempt < props.getLlmRetry()) {
                    try { Thread.sleep(backoff); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new LlmCallException("重试被中断", ie);
                    }
                }
            }
        }
        throw new LlmCallException("LLM 调用失败（含 " + props.getLlmRetry() + " 次退避重试）: " + rootMessage(last), last);
    }

    private static String rootMessage(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        return e.getMessage();
    }
}
