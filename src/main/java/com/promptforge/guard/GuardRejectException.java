/*
 * 语言: Java 17 · 文件: GuardRejectException.java · 靶: 消费闸拒绝的强类型承载
 * 状态码由类型决定，不做消息字符串匹配——「输入超过字数上限」含"限"字曾被误判 429
 */
package com.promptforge.guard;

import org.springframework.http.HttpStatus;

public class GuardRejectException extends RuntimeException {

    private final HttpStatus status;

    public GuardRejectException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
