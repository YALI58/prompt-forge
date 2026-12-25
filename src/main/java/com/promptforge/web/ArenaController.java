/*
 * 语言: Java 17 · 文件: ArenaController.java · 运行时: Spring MVC · 靶: 竞技场 REST 入口
 * POST /forge/arena 两种用法：
 *   {"prompt":"..."}                    → 一键竞技场：先 forge 后 judge，返回完整链
 *   {"original":"...","optimized":"..."} → 只判定（已有两版时复用，不重复烧 forge 的 token）
 */
package com.promptforge.web;

import com.promptforge.core.ArenaService;
import com.promptforge.core.ForgeOrchestrator;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/forge")
public class ArenaController {

    private final ForgeOrchestrator orchestrator;
    private final ArenaService arena;

    public ArenaController(ForgeOrchestrator orchestrator, ArenaService arena) {
        this.orchestrator = orchestrator;
        this.arena = arena;
    }

    @PostMapping("/arena")
    public ArenaResponse run(@RequestBody ArenaRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        ForgeReport report = null;
        String original, optimized;
        if (request.original() != null && request.optimized() != null) {
            original = request.original();
            optimized = request.optimized();
        } else if (request.prompt() != null && !request.prompt().isBlank()) {
            report = orchestrator.forge(request.prompt(), "spring");
            original = report.originalPrompt();
            optimized = report.finalPrompt();
        } else {
            throw new IllegalArgumentException("prompt 或 original+optimized 二选一");
        }
        ArenaService.ArenaResult result = arena.judge(original, optimized);
        return new ArenaResponse(report, result);
    }

    public record ArenaRequest(String prompt, String original, String optimized) {
    }

    public record ArenaResponse(ForgeReport forgeReport, ArenaService.ArenaResult arena) {
    }
}
