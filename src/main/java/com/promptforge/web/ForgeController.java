/*
 * 语言: Java 17 · 文件: ForgeController.java · 运行时: Spring MVC · 靶: REST 入口
 * POST /forge/run：烂 prompt 进 → 轮次报告出
 */
package com.promptforge.web;

import com.promptforge.core.ForgeOrchestrator;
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

    public ForgeController(ForgeOrchestrator orchestrator) {
        this.orchestrator = orchestrator;
    }

    @PostMapping("/run")
    public ForgeReport run(@RequestBody RunRequest request) {
        if (request == null || request.prompt() == null || request.prompt().isBlank()) {
            throw new IllegalArgumentException("prompt 不能为空");
        }
        return orchestrator.forge(request.prompt());
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "ok", "service", "prompt-forge");
    }

    public record RunRequest(String prompt) {
    }
}
