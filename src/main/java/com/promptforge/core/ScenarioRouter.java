/*
 * 语言: Java 17 · 文件: ScenarioRouter.java · 运行时: Spring 服务 · 靶: LLM 单调用分类
 * 输入 prompt → 四类场景。温度 0.1 压分类抖动；分类输出异常一律兜底 QA
 * （权重最中性的场景）——路由失败不该打断 forge 主流程
 */
package com.promptforge.core;

import com.promptforge.guard.LlmCaller;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ScenarioRouter {

    private static final String ROUTE_SYSTEM = """
            你是提示词分类器。把用户给出的提示词分到且只分到一个类别：
            - code：编程/工程/技术实现类任务
            - structured：表格/报告/文档等结构化产出任务
            - creative：文案/故事/设计等创意类任务
            - qa：咨询/问答/分析类任务
            只输出一个类别单词，不要解释。""";

    private final LlmCaller llm;

    public ScenarioRouter(LlmCaller llm) {
        this.llm = llm;
    }

    public Scenario route(String prompt) {
        try {
            String out = llm.call(ROUTE_SYSTEM, prompt, 0.1);
            String cleaned = out == null ? "" : out.trim().toLowerCase();
            for (Scenario s : Scenario.values()) {
                if (cleaned.contains(s.code())) {
                    log.info("[路由] → {}", s.code());
                    return s;
                }
            }
        } catch (Exception e) {
            log.warn("[路由] 分类失败，兜底 qa: {}", e.getMessage());
        }
        return Scenario.QA;
    }
}
