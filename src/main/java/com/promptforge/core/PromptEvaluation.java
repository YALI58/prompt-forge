/*
 * 语言: Java 17 · 文件: PromptEvaluation.java · 运行时: 纯 record · 靶: 评估器结构化输出的 Java 映射
 * 六维度量化评估结果。只信 total 做终止判断（实测子维度 ±1 抖动），
 * 子维度用于向用户展示「哪一维最弱」——反馈给改写器时也按维度名引用
 */
package com.promptforge.core;

import java.util.Map;

public record PromptEvaluation(int total,
                               int clarity,
                               int completeness,
                               int executability,
                               int constraints,
                               int robustness,
                               int outputDiscipline,
                               String verdict,
                               String feedback) {

    public static final int MAX_TOTAL = 60;

    /** 各维度名 → 分数（报告曲线与「最弱维度」归因用） */
    public Map<String, Integer> dimensions() {
        return Map.of(
                "clarity", clarity,
                "completeness", completeness,
                "executability", executability,
                "constraints", constraints,
                "robustness", robustness,
                "outputDiscipline", outputDiscipline);
    }

    /** 最弱维度名（改写器下一轮的靶点归因） */
    public String weakestDimension() {
        return dimensions().entrySet().stream()
                .min(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("clarity");
    }

    public boolean passed() {
        return "PASS".equalsIgnoreCase(verdict);
    }
}
