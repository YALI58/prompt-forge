/*
 * 语言: Java 17 · 文件: ForgeReport.java · 运行时: 纯 record · 靶: REST 响应与测试台图表的数据源
 * 一场 forge 的完整轮次报告：评分曲线（逐轮）、final 取历史最高分版本
 */
package com.promptforge.web;

import com.promptforge.core.PromptEvaluation;

import java.util.List;

public record ForgeReport(String originalPrompt,
                          String chain,
                          String scenario,
                          int originalScore,
                          double originalWeightedScore,
                          List<Round> rounds,
                          String finalPrompt,
                          int finalScore,
                          double finalWeightedScore,
                          int improvedBy,
                          String stopReason,
                          long elapsedMs) {

    /** 单轮记录：改写后的 prompt + 六维评估 + 场景加权分 */
    public record Round(int round,
                        String prompt,
                        PromptEvaluation evaluation,
                        double weightedScore) {
    }
}
