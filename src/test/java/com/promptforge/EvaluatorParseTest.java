/*
 * 语言: Java 17 · 文件: EvaluatorParseTest.java · 靶: EvaluatorService 的 JSON 提取与解析
 * LLM 输出形态千奇百怪：裸 JSON / ```json 围栏 / 带前后缀解释——解析必须全部吃下
 */
package com.promptforge.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvaluatorParseTest {

    private final EvaluatorService service = new EvaluatorService(null, null);

    @Test
    void parses_bare_json() {
        var e = service.parse("{\"total\":42,\"clarity\":7,\"completeness\":7,\"executability\":7,\"constraints\":7,\"robustness\":7,\"outputDiscipline\":7,\"verdict\":\"PASS\",\"feedback\":\"ok\"}");
        assertEquals(42, e.total());
        assertEquals("PASS", e.verdict());
    }

    @Test
    void parses_fenced_json_with_prefix_noise() {
        var e = service.parse("评估结果如下：\n```json\n{\"total\":40,\"clarity\":7,\"completeness\":6,\"executability\":7,\"constraints\":6,\"robustness\":7,\"outputDiscipline\":7,\"verdict\":\"PASS\",\"feedback\":\"x\"}\n```");
        assertEquals(40, e.total());
        assertTrue(e.passed());
    }

    @Test
    void total_is_recomputed_from_dimensions_when_llm_miscounts() {
        // LLM 偶发算错总分：维度和 6+6+6+6+6+6=36 ≠ 20——以维度和为准
        var e = service.parse("{\"total\":20,\"clarity\":6,\"completeness\":6,\"executability\":6,\"constraints\":6,\"robustness\":6,\"outputDiscipline\":6,\"verdict\":\"NEEDS_IMPROVEMENT\",\"feedback\":\"f\"}");
        assertEquals(36, e.total());
    }

    @Test
    void garbage_scores_zero_not_exception() {
        var e = service.parse("我觉得这个提示词还行，大概 8 分吧");
        assertEquals(0, e.total());
        assertEquals("NEEDS_IMPROVEMENT", e.verdict());
    }

    @Test
    void extractJson_finds_balanced_object_inside_text() {
        String out = EvaluatorService.extractJson("前言 {\"a\":{\"b\":1}} 后记");
        assertEquals("{\"a\":{\"b\":1}}", out);
    }

    @Test
    void weakest_dimension_is_reported() {
        var e = service.parse("{\"total\":36,\"clarity\":2,\"completeness\":6,\"executability\":6,\"constraints\":6,\"robustness\":6,\"outputDiscipline\":6,\"verdict\":\"NEEDS_IMPROVEMENT\",\"feedback\":\"f\"}");
        assertEquals("clarity", e.weakestDimension());
    }
}
