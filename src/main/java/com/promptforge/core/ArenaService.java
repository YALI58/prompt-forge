/*
 * 语言: Java 17 · 文件: ArenaService.java · 运行时: Spring 服务 · 靶: LLM-as-judge 盲评竞技场
 * 判定协议（蓝图 SC4）：
 *   1. judge 不见"原版/优化版"标签——只知 A/B，位置随机
 *   2. AB 与 BA 两种顺序各评一次（防位置偏差：LLM 偏爱先出现的选项）
 *   3. 两次结论一致才定胜负；不一致判 tie——分歧本身就是信息（两版差距在噪声内）
 * judge 温度 0.1：判定类调用压方差
 */
package com.promptforge.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.promptforge.guard.LlmCaller;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ArenaService {

    private static final String JUDGE_SYSTEM = """
            你是提示词质量盲评裁判。给你两个提示词 A 和 B，评估哪个作为"给 AI 的指令"更有效
            （意图清晰、可执行性强、约束完备）。你不知道也不需要知道它们的来源。
            严格只输出一个 JSON：{"winner":"A"或"B"或"tie","reason":"不超过30字"}
            质量相当就输出 tie，不要强行分胜负。""";

    private final LlmCaller llm;
    private final ObjectMapper mapper = new ObjectMapper();

    public ArenaService(LlmCaller llm) {
        this.llm = llm;
    }

    public record Verdict(String order, String winner, String reason) {
    }

    public record ArenaResult(String winner, String reason, java.util.List<Verdict> rounds) {
    }

    /**
     * @param original  原始 prompt
     * @param optimized 优化后 prompt
     */
    public ArenaResult judge(String original, String optimized) {
        Verdict ab = runOrder(original, optimized, "AB");
        Verdict ba = runOrder(optimized, original, "BA");
        log.info("[竞技场] AB={} BA={} → {}", ab.winner(), ba.winner(), consensus(ab, ba));

        // BA 轮的 A/B 指向与 AB 轮相反，归一化到"原版/优化版"视角
        String baWinnerNormalized = switch (ba.winner()) {
            case "A" -> "optimized";
            case "B" -> "original";
            default -> "tie";
        };
        String abWinnerNormalized = switch (ab.winner()) {
            case "A" -> "original";
            case "B" -> "optimized";
            default -> "tie";
        };
        boolean agree = abWinnerNormalized.equals(baWinnerNormalized);
        String winner = agree ? abWinnerNormalized : "tie";
        String reason = agree ? ab.reason()
                : "两轮位置对调结论不一致（AB=" + abWinnerNormalized + ", BA=" + baWinnerNormalized + "），差距在噪声内";
        return new ArenaResult(winner, reason, java.util.List.of(ab, ba));
    }

    private Verdict runOrder(String first, String second, String order) {
        String user = "【A】\n" + first + "\n\n【B】\n" + second;
        String out = llm.call(JUDGE_SYSTEM, user, 0.1);
        return parseVerdict(order, out);
    }

    Verdict parseVerdict(String order, String raw) {
        try {
            String json = extractJson(raw);
            var node = mapper.readTree(json);
            String winner = node.path("winner").asText("tie").trim().toUpperCase();
            if (!winner.equals("A") && !winner.equals("B") && !winner.equals("TIE")) {
                winner = "TIE";
            }
            return new Verdict(order, winner, node.path("reason").asText(""));
        } catch (Exception e) {
            log.warn("[竞技场] judge 输出解析失败，记 tie: {}", e.getMessage());
            return new Verdict(order, "TIE", "judge 输出解析失败");
        }
    }

    private static String consensus(Verdict ab, Verdict ba) {
        String a = switch (ab.winner()) {
            case "A" -> "original";
            case "B" -> "optimized";
            default -> "tie";
        };
        String b = switch (ba.winner()) {
            case "A" -> "optimized";
            case "B" -> "original";
            default -> "tie";
        };
        return a.equals(b) ? a : "tie";
    }

    /** 与 EvaluatorService 同款提取逻辑：容忍围栏与前后缀 */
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
