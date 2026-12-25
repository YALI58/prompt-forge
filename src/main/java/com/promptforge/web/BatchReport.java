/*
 * 语言: Java 17 · 文件: BatchReport.java · 靶: 金标跑批的报告结构
 */
package com.promptforge.web;

import java.util.List;
import java.util.Map;

public record BatchReport(String goldenPath,
                          int total,
                          List<ItemResult> items,
                          Summary summary) {

    public record ItemResult(String id,
                             String prompt,
                             String scenario,
                             String expectScenario,
                             int originalScore,
                             int finalScore,
                             int improvedBy,
                             int rounds,
                             String stopReason) {
    }

    /**
     * @param passRate        达到 pass-threshold 的比例
     * @param avgImprovement  平均分差
     * @param avgRounds       平均轮数
     * @param scenarioRouted  路由命中 expectScenario 的比例
     */
    public record Summary(double passRate,
                          double avgImprovement,
                          double avgRounds,
                          double scenarioRouted,
                          Map<String, Integer> scenarioDist) {
    }
}
