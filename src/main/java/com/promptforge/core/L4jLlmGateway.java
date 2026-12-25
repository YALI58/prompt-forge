/*
 * 语言: Java 17 · 文件: L4jLlmGateway.java · 运行时: Spring 单例 · 靶: LangChain4j 链的网关实现
 * langchain4j-open-ai 的 OpenAiChatModel 指 NIM（OpenAI 兼容端点，baseUrl 带 /v1——
 * ragent 魔改 C 验证过的路径规则）。per-call 温度走 ChatRequest.Builder.temperature
 * 重试/超时与 Spring AI 链共享 RetryingLlm——双链对跑时这条闸同样生效
 */
package com.promptforge.core;

import com.promptforge.config.ForgeProperties;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.openai.OpenAiChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class L4jLlmGateway implements LlmGateway {

    private final OpenAiChatModel model;
    private final ForgeProperties props;

    public L4jLlmGateway(ForgeProperties props) {
        this.props = props;
        this.model = OpenAiChatModel.builder()
                .baseUrl(props.getL4j().getBaseUrl())
                .apiKey(props.getL4j().getApiKey())
                .modelName(props.getL4j().getModel())
                .build();
        log.info("[l4j] OpenAiChatModel 就绪: {} @ {}", props.getL4j().getModel(), props.getL4j().getBaseUrl());
    }

    @Override
    public String chain() {
        return "l4j";
    }

    @Override
    public String call(String system, String user, double temperature) {
        return RetryingLlm.withRetry(() -> model.chat(ChatRequest.builder()
                        .messages(SystemMessage.from(system), UserMessage.from(user))
                        .temperature(temperature)
                        .build())
                .aiMessage().text(), props);
    }
}
