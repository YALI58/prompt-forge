/*
 * 语言: Java 17 · 文件: ForgeOrchestrator.java · 运行时: Spring 服务 · 靶: evaluator-optimizer 主循环
 * 官方示例的五个痛点在这里全部修掉：
 *   1. 轮数上限（无限递归 → maxRounds）
 *   2. 二元评估（PASS/NEEDS → 0-60 量化分 + 六维度）
 *   3. memory 雪球（全量堆 context → 只传上一轮的结构化评估）
 *   4. 领域写死（代码题维度 → 通用六维度，批次 2 再加场景路由）
 *   5. final 取最后版本（可能倒退 → 历史最高分版本）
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

    private final EvaluatorService evaluator;
    private final OptimizerService optimizer;
    private final ForgeProperties props;

    public ForgeOrchestrator(EvaluatorService evaluator, OptimizerService optimizer, ForgeProperties props) {
        this.evaluator = evaluator;
        this.optimizer = optimizer;
        this.props = props;
    }

    public ForgeReport forge(String rawPrompt) {
        long t0 = System.currentTimeMillis();

        // 先评原始 prompt——「improvedBy 提升幅度」需要这个基线
        PromptEvaluation originalEval = evaluator.evaluate(rawPrompt);
        log.info("[forge] 原始分 {}/60", originalEval.total());

        List<ForgeReport.Round> rounds = new ArrayList<>();
        String currentPrompt = rawPrompt;
        PromptEvaluation currentEval = originalEval;
        String stopReason = "max-rounds";
        int bestScore = originalEval.total();
        String bestPrompt = rawPrompt;

        for (int round = 1; round <= props.getMaxRounds(); round++) {
            String candidate;
            PromptEvaluation eval;
            try {
                candidate = optimizer.optimize(currentPrompt, round, round == 1 ? null : currentEval);
                eval = evaluator.evaluate(candidate);
            } catch (LlmCallException e) {
                // 引擎失灵（超时+退避重试仍败）：终止循环，final 保留已完成轮次的历史最优——绝不重试风暴
                log.warn("[forge] 引擎失灵: {}", e.getMessage());
                stopReason = "engine-down(" + e.getMessage() + ")";
                break;
            }
            rounds.add(new ForgeReport.Round(round, candidate, eval));
            log.info("[forge] round={} 分数 {}/60 ({}{})", round, eval.total(), eval.verdict(),
                    eval.total() < bestScore ? "，倒退" : "");

            if (eval.total() >= bestScore) {
                bestScore = eval.total();
                bestPrompt = candidate;
            }
            currentPrompt = candidate;
            currentEval = eval;

            if (eval.total() >= props.getPassThreshold()) {
                stopReason = "pass-threshold(" + eval.total() + "/60 ≥ " + props.getPassThreshold() + ")";
                break;
            }
            if (props.isStopOnRegress() && eval.total() < bestScore) {
                // 本轮比历史最优差：停止，final 取历史最优版本
                stopReason = "regress(" + eval.total() + " < best " + bestScore + ")";
                break;
            }
        }

        int improvedBy = bestScore - originalEval.total();
        log.info("[forge] 结束: {} 轮, {} → {}/60 (+{}), 原因: {}",
                rounds.size(), originalEval.total(), bestScore, improvedBy, stopReason);

        return new ForgeReport(rawPrompt, originalEval.total(), List.copyOf(rounds),
                bestPrompt, bestScore, improvedBy, stopReason,
                System.currentTimeMillis() - t0);
    }
}
