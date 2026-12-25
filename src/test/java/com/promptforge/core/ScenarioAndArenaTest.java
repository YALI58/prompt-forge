/*
 * 语言: Java 17 · 文件: ScenarioTest.java + ArenaParseTest.java 合并靶
 * 路由权重的数学正确性 + judge 解析容错
 */
package com.promptforge.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioAndArenaTest {

    private PromptEvaluation eval(int c, int comp, int exec, int con, int rob, int out) {
        return new PromptEvaluation(c + comp + exec + con + rob + out,
                c, comp, exec, con, rob, out, "NEEDS_IMPROVEMENT", "f");
    }

    @Test
    void code_scenario_doubles_executability() {
        // CODE: executability 权重 2 → 提高该维应显著抬升加权分
        PromptEvaluation weakExec = eval(10, 10, 2, 10, 10, 10);   // exec=2 拖后腿
        PromptEvaluation strongExec = eval(10, 10, 10, 10, 10, 10);
        double weak = Scenario.CODE.weightedScore(weakExec);
        double strong = Scenario.CODE.weightedScore(strongExec);
        assertTrue(strong - weak > 5, "executability 双倍权重应产生显著分差，实际 " + (strong - weak));
    }

    @Test
    void weighted_score_stays_on_0_60_scale() {
        PromptEvaluation perfect = eval(10, 10, 10, 10, 10, 10);
        for (Scenario s : Scenario.values()) {
            double w = s.weightedScore(perfect);
            assertEquals(60.0, w, 0.11, s + " 满分应归一到 60");
        }
    }

    @Test
    void from_code_falls_back_to_qa() {
        assertEquals(Scenario.QA, Scenario.fromCode("nonsense"));
        assertEquals(Scenario.CODE, Scenario.fromCode("CODE"));
    }

    @Test
    void arena_parses_fenced_and_bare_json() {
        ArenaService svc = new ArenaService(null);
        var v1 = svc.parseVerdict("AB", "```json\n{\"winner\":\"B\",\"reason\":\"r\"}\n```");
        assertEquals("B", v1.winner());
        var v2 = svc.parseVerdict("BA", "我觉得 A 好 {\"winner\": \"A\", \"reason\": \"x\"} 完毕");
        assertEquals("A", v2.winner());
        var v3 = svc.parseVerdict("AB", "完全无法解析");
        assertEquals("TIE", v3.winner());
    }
}
