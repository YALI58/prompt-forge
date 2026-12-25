/*
 * 语言: Java 17 · 文件: ForgeReport.java · 运行时: 纯 record · 靶: REST 响应与测试台图表的数据源
 * 一场 forge 的完整轮次报告：评分曲线（逐轮）、final 取历史最高分版本
 */
package com.promptforge.web;

import com.promptforge.core.PromptEvaluation;

import java.util.List;

public record ForgeReport(String originalPrompt,
                          int originalScore,
                          List<Round> rounds,
                          String finalPrompt,
                          int finalScore,
                          int improvedBy,
                          String stopReason,
                          long elapsedMs) {

    /** 单轮记录：改写后的 prompt + 对它的评估 */
    public record Round(int round,
                        String prompt,
                        PromptEvaluation evaluation) {
    }
}
