/*
 * 语言: Java 17 · 文件: LlmCallException.java · 靶: LLM 调用失败的三态区分
 */
package com.promptforge.guard;

public class LlmCallException extends RuntimeException {

    public LlmCallException(String message, Throwable cause) {
        super(message, cause);
    }
}
