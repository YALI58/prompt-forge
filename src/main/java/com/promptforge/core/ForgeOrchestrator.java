/*
 * 语言: Java 17 · 文件: ForgeOrchestrator.java · 运行时: Spring 服务 · 靶: evaluator-optimizer 主循环
 * 官方示例的五个痛点在这里全部修掉：
 *   1. 轮数上限（无限递归 → maxRounds）
 *   2. 二元评估（PASS/NEEDS → 0-60 量化分 + 六维度）
 *   3. memory 雪球（全量堆 context → 只传上一轮的结构化评估）
 *   4. 领域写死（代码题维度 → 场景路由 + 分场景权重与策略）
 *   5. final 取最后版本（可能倒退 → 历史最高分版本）
 * 终止判断用「场景加权分」：阈值跨场景同量纲（都归一回 0-60）
 */
package com.promptforge.core;

import com.promptforge.config.ForgeProperties;
import com.promptforge.guard.LlmCallException;
import com.promptforge.web.ForgeReport;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class ForgeOrchestrator {

    private final LlmGatewayRegistry registry;
    private final ForgeProperties props;

    public ForgeOrchestrator(LlmGatewayRegistry registry, ForgeProperties props) {
        this.registry = registry;
        this.props = props;
    }

    /**
     * @param chain "spring" 或 "l4j"——同一业务代码跑在两个框架的网关上，
     *              双跑对账时变量只剩框架调用方式本身
     */
    public ForgeReport forge(String rawPrompt, String chain) {
        long t0 = System.currentTimeMillis();
        LlmGateway gateway = registry.get(chain);
        EvaluatorService evaluator = new EvaluatorService(gateway, props);
        OptimizerService optimizer = new OptimizerService(gateway, props);
        ScenarioRouter router = new ScenarioRouter(gateway);

        Scenario scenario = router.route(rawPrompt);

        PromptEvaluation originalEval = evaluator.evaluate(rawPrompt);
        double originalWeighted = scenario.weightedScore(originalEval);
        log.info("[forge] 场景={} 原始分 {}/60 (加权 {})", scenario.code(), originalEval.total(), originalWeighted);

        List<ForgeReport.Round> rounds = new ArrayList<>();
        String currentPrompt = rawPrompt;
        PromptEvaluation currentEval = originalEval;
        String stopReason = "max-rounds";
        double bestWeighted = originalWeighted;
        int bestRaw = originalEval.total();
        String bestPrompt = rawPrompt;

        for (int round = 1; round <= props.getMaxRounds(); round++) {
            String candidate;
            PromptEvaluation eval;
            try {
                candidate = optimizer.optimize(currentPrompt, round, round == 1 ? null : currentEval,
                        scenario.strategyHint());
                eval = evaluator.evaluate(candidate);
            } catch (LlmCallException e) {
                log.warn("[forge] 引擎失灵: {}", e.getMessage());
                stopReason = "engine-down(" + e.getMessage() + ")";
                break;
            }
            double weighted = scenario.weightedScore(eval);
            rounds.add(new ForgeReport.Round(round, candidate, eval, weighted));
            log.info("[forge] round={} 分数 {}/60 (加权 {}) {}", round, eval.total(), weighted,
                    weighted < bestWeighted ? "，倒退" : "");

            if (weighted >= bestWeighted) {
                bestWeighted = weighted;
                bestRaw = eval.total();
                bestPrompt = candidate;
            }
            currentPrompt = candidate;
            currentEval = eval;

            if (weighted >= props.getPassThreshold()) {
                stopReason = "pass-threshold(加权 " + weighted + " ≥ " + props.getPassThreshold() + ")";
                break;
            }
            if (props.isStopOnRegress() && weighted < bestWeighted) {
                stopReason = "regress(加权 " + weighted + " < best " + bestWeighted + ")";
                break;
            }
        }

        double improvedBy = bestWeighted - originalWeighted;
        log.info("[forge] 结束: {} 轮, {} → {}/60 (加权 +{}), 原因: {}",
                rounds.size(), originalEval.total(), bestRaw, improvedBy, stopReason);

        return new ForgeReport(rawPrompt, chain, scenario.code(), originalEval.total(), originalWeighted,
                List.copyOf(rounds), bestPrompt, bestRaw, bestWeighted, (int) Math.round(improvedBy),
                stopReason, System.currentTimeMillis() - t0);
    }
}
