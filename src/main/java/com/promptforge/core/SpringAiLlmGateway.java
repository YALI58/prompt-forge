/*
 * 语言: Java 17 · 文件: SpringAiLlmGateway.java · 运行时: Spring 单例 · 靶: Spring AI 链的网关实现
 * ChatClient（starter 装配，读 spring.ai.openai.*）+ 共享重试模板。
 * 原 LlmCaller 更名而来：超时/退避逻辑收敛进 RetryingLlm，本类只做 Spring AI 调用
 */
package com.promptforge.core;

import com.promptforge.config.ForgeProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

@Component
public class SpringAiLlmGateway implements LlmGateway {

    private final ChatClient chatClient;
    private final ForgeProperties props;

    public SpringAiLlmGateway(ChatClient.Builder builder, ForgeProperties props) {
        this.chatClient = builder.build();
        this.props = props;
    }

    @Override
    public String chain() {
        return "spring";
    }

    @Override
    public String call(String system, String user, double temperature) {
        return RetryingLlm.withRetry(() -> {
            // 显式 Builder 变量：自引用泛型在链式内联处推断失败
            OpenAiChatOptions.Builder ob = OpenAiChatOptions.builder().temperature(temperature);
            return chatClient.prompt()
                    .system(system)
                    .user(user)
                    .options(ob)
                    .call()
                    .content();
        }, props);
    }
}
