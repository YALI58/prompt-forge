/*
 * 语言: Java 17 · 文件: ForgeProperties.java · 运行时: Spring Boot 4.1 · 靶: prompt-forge 本机服务
 * forge.* 配置：循环上限 / 终止阈值 / 双角色温度（评估低温求稳，改写高温求创造性）
 */
package com.promptforge.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "forge")
public class ForgeProperties {

    /** 评估-优化循环轮数上限（官方实现无上限会无限递归，这是第一批修掉的坑） */
    private int maxRounds = 5;

    /** 总分(0-60)达到即 PASS；只信总分——实测子维度 ±1 抖动，不参与终止判断 */
    private int passThreshold = 48;

    /** 分数倒退即停 */
    private boolean stopOnRegress = true;

    /** 评估器温度：低温求稳定（实测 0.3 下总分零波动） */
    private double evalTemperature = 0.3;

    /** 改写器温度：适度创造性 */
    private double optimizeTemperature = 0.7;

    /** 输入硬顶字符数（LLM10：防 token 爆炸） */
    private int maxInputChars = 4000;

    /** 每 IP 每小时 forge 次数 */
    private int rateLimitPerIp = 10;

    /** 全站每日 LLM 调用次数熔断线 */
    private int dailyBudgetCalls = 600;

    /** 单次 LLM 调用超时毫秒 */
    private long llmTimeoutMs = 60000;

    /** LLM 失败重试次数（指数退避），仍败标"引擎失灵"不再重试 */
    private int llmRetry = 2;

    /** LangChain4j 链配置（NIM OpenAI 兼容端点，baseUrl 必须带 /v1） */
    private L4j l4j = new L4j();

    @lombok.Data
    public static class L4j {
        private String baseUrl = "https://integrate.api.nvidia.com/v1";
        private String apiKey = "";
        private String model = "qwen/qwen4-35b-a3b";
    }
}
