/*
 * 语言: Java 17 · 文件: LlmGatewayRegistry.java · 靶: 链注册表
 * 按链名收集全部 LlmGateway 实现（spring / l4j），orchestrator 按请求选链
 */
package com.promptforge.core;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class LlmGatewayRegistry {

    private final Map<String, LlmGateway> byChain;

    public LlmGatewayRegistry(List<LlmGateway> gateways) {
        this.byChain = gateways.stream().collect(Collectors.toMap(LlmGateway::chain, Function.identity()));
    }

    public LlmGateway get(String chain) {
        LlmGateway gateway = byChain.get(chain);
        if (gateway == null) {
            throw new IllegalArgumentException("未知链: " + chain + "（支持 " + byChain.keySet() + "）");
        }
        return gateway;
    }

    public java.util.Set<String> chains() {
        return byChain.keySet();
    }
}
