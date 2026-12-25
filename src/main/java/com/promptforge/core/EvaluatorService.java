/*
 * 语言: Java 17 · 文件: EvaluatorService.java · 运行时: Spring AI 2.1 ChatClient · 靶: NIM qwen4
 * 评估器：六维度量化打分 + 结构化 JSON 输出。prompt 资产来自体验③实测（总分零波动），
 * 温度 0.3 锁稳定；LLM 输出可能带 ```json 围栏或前后缀，统一剥离提取再解析
 */
package com.promptforge.core;

import com.promptforge.config.ForgeProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class EvaluatorService {

    private static final String EVAL_SYSTEM = """
            你是提示词评估专家。对给定的提示词按 6 个维度打分（每维 1-10，整数）：
            1. clarity 清晰度：意图是否明确、有无歧义
            2. completeness 完整性：背景/输入/输出要求是否齐备
            3. executability 可执行性：AI 拿到后能否直接开始执行
            4. constraints 约束充分性：边界、限制、反例是否明确
            5. robustness 鲁棒性：输入含糊或超范围时行为是否有定义
            6. outputDiscipline 输出规范：格式/长度/结构要求是否可验收
            严格只输出一个 JSON 对象，不要代码块围栏，不要任何解释：
            {"total":0-60整数,"clarity":n,"completeness":n,"executability":n,"constraints":n,"robustness":n,"outputDiscipline":n,"verdict":"PASS"或"NEEDS_IMPROVEMENT","feedback":"不超过40字的一句话，指出最弱维度和最该补什么"}
            total 必须等于六个维度之和。""";

    private final ChatClient chatClient;
    private final ForgeProperties props;

    public EvaluatorService(ChatClient.Builder builder, ForgeProperties props) {
        // 允许 null builder：解析/提取是静态逻辑，单测不注入 LLM 客户端
        this.chatClient = builder == null ? null : builder.build();
        this.props = props;
    }

    public PromptEvaluation evaluate(String prompt) {
        String raw = chatClient.prompt()
                .system(EVAL_SYSTEM)
                .user(prompt)
                .call()
                .content();
        return parse(raw);
    }

    /**
     * 剥 ```json 围栏 / 前后缀噪声后解析；total 与维度和不一致时以维度和为准——
     * LLM 偶发算错总分，维度和才是它真正打出去的分
     */
    PromptEvaluation parse(String raw) {
        String json = extractJson(raw);
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var node = mapper.readTree(json);
            int clarity = node.path("clarity").asInt(0);
            int completeness = node.path("completeness").asInt(0);
            int executability = node.path("executability").asInt(0);
            int constraints = node.path("constraints").asInt(0);
            int robustness = node.path("robustness").asInt(0);
            int outputDiscipline = node.path("outputDiscipline").asInt(0);
            int total = clarity + completeness + executability + constraints + robustness + outputDiscipline;
            String verdict = node.path("verdict").asText("NEEDS_IMPROVEMENT");
            String feedback = node.path("feedback").asText("");
            log.info("[评估] total={}/60 verdict={} 最弱={}", total, verdict, weakest(clarity, completeness, executability, constraints, robustness, outputDiscipline));
            return new PromptEvaluation(total, clarity, completeness, executability,
                    constraints, robustness, outputDiscipline, verdict, feedback);
        } catch (Exception e) {
            log.warn("[评估] JSON 解析失败，记零分兜底: {}", e.getMessage());
            return new PromptEvaluation(0, 0, 0, 0, 0, 0, 0, "NEEDS_IMPROVEMENT", "评估输出解析失败: " + raw);
        }
    }

    private static String weakest(int... dims) {
        String[] names = {"clarity", "completeness", "executability", "constraints", "robustness", "outputDiscipline"};
        int min = Integer.MAX_VALUE, idx = 0;
        for (int i = 0; i < dims.length; i++) if (dims[i] < min) { min = dims[i]; idx = i; }
        return names[idx];
    }

    /** 提取首个平衡的 JSON 对象（容忍 ``` 围栏与解释性前后缀） */
    static String extractJson(String raw) {
        if (raw == null) return "{}";
        int start = raw.indexOf('{');
        if (start < 0) return "{}";
        int depth = 0;
        boolean inStr = false, esc = false;
        for (int i = start; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (esc) { esc = false; continue; }
            if (c == '\\') { esc = true; continue; }
            if (c == '"') inStr = !inStr;
            if (inStr) continue;
            if (c == '{') depth++;
            if (c == '}') { depth--; if (depth == 0) return raw.substring(start, i + 1); }
        }
        return "{}";
    }
}
