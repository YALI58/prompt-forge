/*
 * 语言: Java 17 · 文件: Scenario.java · 靶: 场景路由的维度权重与改写策略载体
 * 四类输入场景（蓝图 §1 SC2）。权重设计原则：每个场景有一个「双倍维度」——
 * 该场景下最能决定 prompt 成败的维度权重×2，其余×1 上下浮动；
 * 加权总分归一回 0-60，与原始六维总分同量纲，阈值语义跨场景一致
 */
package com.promptforge.core;

import java.util.Map;

public enum Scenario {

    /** 代码/工程类：可执行性双倍——拿到的代码能不能直接跑是命门 */
    CODE("code",
            Map.of("clarity", 1.0, "completeness", 1.0, "executability", 2.0,
                   "constraints", 1.5, "robustness", 1.0, "outputDiscipline", 1.5),
            "本提示词属代码/工程场景：优化后的版本必须要求输出可直接运行的完整代码，"
                    + "含语言/依赖版本、错误处理与最小可运行示例；环境假设（版本、库）写成待确认项而非硬编码。"),

    /** 结构化产出类：完整性+输出规范双倍——字段齐不齐、格式能不能验收 */
    STRUCTURED("structured",
            Map.of("clarity", 1.0, "completeness", 2.0, "executability", 1.0,
                   "constraints", 1.0, "robustness", 1.0, "outputDiscipline", 2.0),
            "本提示词属结构化产出场景：优化后的版本必须给出明确的输出模板（字段/格式/长度），"
                    + "缺字段时的降级行为要写明；{{变量}} 占位符逐字保留。"),

    /** 创意类：清晰度+完整性+鲁棒性浮动加权——发散输入下意图锚点更重要 */
    CREATIVE("creative",
            Map.of("clarity", 1.5, "completeness", 1.5, "executability", 0.5,
                   "constraints", 1.0, "robustness", 1.5, "outputDiscipline", 1.0),
            "本提示词属创意类场景：优化后的版本应锚定风格/受众/篇幅三个维度，"
                    + "保留发散空间但给出边界（不写什么），不要过度约束成模板。"),

    /** 问答/咨询类：清晰度双倍——问题问没问清决定回答质量 */
    QA("qa",
            Map.of("clarity", 2.0, "completeness", 1.0, "executability", 1.5,
                   "constraints", 0.5, "robustness", 1.0, "outputDiscipline", 1.0),
            "本提示词属问答/咨询场景：优化后的版本应要求结论先行、依据随后，"
                    + "信息不足时先追问关键缺口而非直接假设。");

    private final String code;
    private final Map<String, Double> weights;
    private final String strategyHint;

    Scenario(String code, Map<String, Double> weights, String strategyHint) {
        this.code = code;
        this.weights = weights;
        this.strategyHint = strategyHint;
    }

    public String code() {
        return code;
    }

    public Map<String, Double> weights() {
        return weights;
    }

    public String strategyHint() {
        return strategyHint;
    }

    /**
     * 加权总分（归一回 0-60，与原始六维总分同量纲）
     */
    public double weightedScore(PromptEvaluation eval) {
        double sum = 0, weightSum = 0;
        for (Map.Entry<String, Double> e : weights.entrySet()) {
            int dim = switch (e.getKey()) {
                case "clarity" -> eval.clarity();
                case "completeness" -> eval.completeness();
                case "executability" -> eval.executability();
                case "constraints" -> eval.constraints();
                case "robustness" -> eval.robustness();
                case "outputDiscipline" -> eval.outputDiscipline();
                default -> 0;
            };
            sum += e.getValue() * dim;
            weightSum += e.getValue();
        }
        // 加权均值（每维 1-10）先除以 10 再乘 60 归一——直接乘 60 会得 600 量纲错
        return weightSum > 0 ? Math.round(sum / weightSum / 10 * PromptEvaluation.MAX_TOTAL * 10) / 10.0 : 0;
    }

    public static Scenario fromCode(String code) {
        for (Scenario s : values()) {
            if (s.code.equalsIgnoreCase(code == null ? "" : code.trim())) {
                return s;
            }
        }
        return QA; // 未知场景兜底：问答类权重最中性
    }
}
