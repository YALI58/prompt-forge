/*
 * 语言: Java 17 · 文件: BatchController.java · 运行时: Spring MVC · 靶: 金标跑批入口
 * POST /forge/batch：整批过一次消费闸（预估 = 条数×3），批内不再逐条闸
 */
package com.promptforge.web;

import com.promptforge.core.BatchRunner;
import com.promptforge.core.GoldenPromptLoader;
import com.promptforge.guard.ConsumptionGuard;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/forge")
public class BatchController {

    private final BatchRunner batchRunner;
    private final GoldenPromptLoader loader;
    private final ConsumptionGuard guard;

    public BatchController(BatchRunner batchRunner, GoldenPromptLoader loader, ConsumptionGuard guard) {
        this.batchRunner = batchRunner;
        this.loader = loader;
        this.guard = guard;
    }

    @PostMapping("/batch")
    public BatchReport run(@RequestBody(required = false) BatchRequest request, HttpServletRequest http) {
        String path = request == null || request.goldenPath() == null || request.goldenPath().isBlank()
                ? "data/golden-prompts.jsonl"
                : request.goldenPath();
        int estimated = loader.load(path).size() * 3;
        String ip = http.getHeader("X-Forwarded-For");
        guard.tryAcquire(ip != null && !ip.isBlank() ? ip.split(",")[0].trim() : http.getRemoteAddr(), estimated);
        try {
            return batchRunner.run(path);
        } catch (RuntimeException e) {
            guard.refund(estimated);
            throw e;
        }
    }

    public record BatchRequest(String goldenPath) {
    }
}
