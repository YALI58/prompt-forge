/*
 * 语言: Java 17 · 文件: BatchRunner.java · 运行时: Spring 服务 · 靶: 金标跑批指标
 * 串行跑批（可复现性优先——LLM 调用并发会互相踩 NIM 速率限制，且串行日志逐条可读）。
 * 指标口径（蓝图 SC 系列）：passRate（加权分达阈）、avgImprovement（分差）、
 * scenarioRouted（路由命中期望场景）、avgRounds
 */
package com.promptforge.core;

import com.promptforge.config.ForgeProperties;
import com.promptforge.web.BatchReport;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class BatchRunner {

    private final GoldenPromptLoader loader;
    private final ForgeOrchestrator orchestrator;
    private final ForgeProperties props;

    public BatchRunner(GoldenPromptLoader loader, ForgeOrchestrator orchestrator, ForgeProperties props) {
        this.loader = loader;
        this.orchestrator = orchestrator;
        this.props = props;
    }

    public BatchReport run(String goldenPath) {
        List<GoldenPromptLoader.GoldenPrompt> cases = loader.load(goldenPath);
        List<BatchReport.ItemResult> items = new ArrayList<>(cases.size());
        int passed = 0, routed = 0;
        double improvementSum = 0, roundsSum = 0;
        Map<String, Integer> scenarioDist = new LinkedHashMap<>();

        for (GoldenPromptLoader.GoldenPrompt c : cases) {
            log.info("[跑批] {} | {} ", c.id(), c.prompt());
            var report = orchestrator.forge(c.prompt(), "spring");
            boolean pass = report.finalWeightedScore() >= props.getPassThreshold();
            boolean routeOk = c.expectScenario().equalsIgnoreCase(report.scenario());
            if (pass) passed++;
            if (routeOk) routed++;
            improvementSum += report.improvedBy();
            roundsSum += report.rounds().size();
            scenarioDist.merge(report.scenario(), 1, Integer::sum);
            items.add(new BatchReport.ItemResult(c.id(), c.prompt(), report.scenario(),
                    c.expectScenario(), report.originalScore(), report.finalScore(),
                    report.improvedBy(), report.rounds().size(), report.stopReason()));
        }

        int n = items.size();
        BatchReport.Summary summary = new BatchReport.Summary(
                n > 0 ? Math.round(passed * 1000.0 / n) / 10.0 : 0,
                n > 0 ? Math.round(improvementSum / n * 10) / 10.0 : 0,
                n > 0 ? Math.round(roundsSum / n * 10) / 10.0 : 0,
                n > 0 ? Math.round(routed * 1000.0 / n) / 10.0 : 0,
                scenarioDist);
        log.info("[跑批] 完成: {} 条 | passRate={} avgImprove={} avgRounds={} routed={}",
                n, summary.passRate(), summary.avgImprovement(), summary.avgRounds(), summary.scenarioRouted());
        return new BatchReport(goldenPath, n, items, summary);
    }
}
