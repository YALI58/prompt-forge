/*
 * 语言: Java 17 · 文件: LlmGateway.java · 靶: 双框架对跑的链抽象
 * 所有 LLM 调用的统一出口：Spring AI 链与 LangChain4j 链各自实现，
 * 上层业务（评估/改写/路由/竞技场）只依赖本接口——换链不换业务代码，
 * 双链对跑的变量被隔离在「框架调用方式」本身
 */
package com.promptforge.core;

public interface LlmGateway {

    /**
     * @return 链名（"spring" / "l4j"），报告与双跑对账用
     */
    String chain();

    /**
     * 单次调用：超时 + 退避重试由实现共享的模板保证，仍败抛 LlmCallException
     */
    String call(String system, String user, double temperature);
}
