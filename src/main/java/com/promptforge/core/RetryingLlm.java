/*
 * 语言: Java 17 · 文件: RetryingLlm.java · 靶: 重试/超时模板（两链共享）
 * LLM10 第 5 层闸：60s 超时 + 指数退避×2，仍败抛 LlmCallException——
 * 重试风暴的防线只写一处，两条链都受它保护
 */
package com.promptforge.core;

import com.promptforge.config.ForgeProperties;
import com.promptforge.guard.LlmCallException;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
public final class RetryingLlm {

    private RetryingLlm() {
    }

    public static String withRetry(Supplier<String> call, ForgeProperties props) {
        Exception last = null;
        for (int attempt = 0; attempt <= props.getLlmRetry(); attempt++) {
            try {
                CompletableFuture<String> future = CompletableFuture.supplyAsync(call);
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
