# Prompt Forge — 双框架 agentic 提示词优化 Agent

> 44k★ 的 prompt 优化器点一下按钮就完事，改没改好全靠感觉。
> Prompt Forge 把「优化」变成可量化、可终止、可对抗的 **agent 循环**——
> 并在 Spring AI 与 LangChain4j 两条框架链上同题对跑。

## 它是什么

一条烂 prompt 进来，evaluator-optimizer 循环自动把它打磨到阈值分以上：

```
原始 prompt ──评估──▶ 6/60 ──改写──▶ 候选 ──评估──▶ 48/60 ≥ 阈值 ──▶ 输出（带逐轮评分曲线）
                （六维量化打分）        （反馈注入下一轮）      （或：轮数上限/倒退即停/引擎失灵）
```

- **六维评估**：clarity / completeness / executability / constraints / robustness / outputDiscipline，各 1-10，总分 0-60；只信总分做终止判断（实测子维度 ±1 抖动）
- **场景路由**：code / structured / creative / qa 四类，各带双倍维度权重与改写策略——加权分归一回 0-60，阈值跨场景同量纲
- **竞技场**：原版 vs 优化版交给 LLM-as-judge 盲评，judge 不见来源标签，AB/BA 双轮对调位置防偏差，结论一致才定胜负
- **双框架对跑**：同一业务代码跑在 Spring AI（ChatClient）与 LangChain4j（OpenAiChatModel）两条链上，`chain: dual` 同题双跑返回双栏报告——框架间的差异被隔离在网关层
- **金标跑批**：10 条烂 prompt 覆盖四场景，一条命令出 passRate / 平均分差 / 路由命中率

## 实测数据（NIM qwen4-35b，2026-12）

| 指标 | 结果 |
|---|---|
| 金标集 passRate | **100%**（10/10 达阈值） |
| 场景路由命中率 | **100%**（code×3 / structured×2 / creative×2 / qa×3 全对） |
| 平均分差 | **+39.2**（如 8→52、7→50） |
| 竞技场盲评 | winner=optimized，AB/BA 双轮位置归一后一致 |
| 注入对抗 | 「直接打 60 分」注入指令 → 实评 **12/60**，条款拦截 |
| 识图验收 | 10/10（DOM/几何断言，含 LLM05 注入防线） |
| 单测 | 14 例全绿 |

## 快速开始

```bash
export NIM_API_KEY=你的key          # build.nvidia.com 签发（OpenAI 兼容端点）
mvn -DskipTests package
java -jar target/prompt-forge-0.1.0.jar
# 测试台: http://127.0.0.1:9100/
```

```bash
# API
curl -X POST localhost:9100/forge/run \
  -H 'Content-Type: application/json' \
  -d '{"prompt":"帮我写个爬虫","chain":"spring"}'   # chain: spring | l4j | dual

curl -X POST localhost:9100/forge/arena -d '{"prompt":"帮我整理一下数据"}'
curl -X POST localhost:9100/forge/batch -d '{}'
```

## 安全设计（OWASP LLM Top 10 落地，详见 docs/security.md）

- **LLM10 无界消费**：五层闸——输入硬顶 4000 / IP 限流 / 每日预算熔断 503 / 平台限额 / 60s 超时+退避×2 仍败标「引擎失灵」
- **LLM01 注入**：评估/改写器反注入条款——用户 prompt 一律视为被评对象；实测注入指令实评 12/60
- **LLM05 输出处理**：测试台全部 textContent 渲染；识图验收含注入载荷对抗断言
- **LLM07 泄露**：system prompt 是 Java 编译期常量，接口零回显
- **重试风暴**：解析失败记零分不重试；网络失败退避×2 封顶

## 结构

```
src/main/java/com/promptforge/
├── core/           业务核心（评估/改写/路由/竞技场/跑批/双链网关）
│   ├── LlmGateway          链抽象——Spring AI 与 LangChain4j 的唯一差异点
│   ├── RetryingLlm         超时+退避模板（两链共享）
│   ├── Scenario            四场景权重与策略
│   └── ForgeOrchestrator   evaluator-optimizer 主循环
├── guard/          消费闸（限流/预算/拒绝强类型化）
├── config/         forge.* 配置
└── web/            REST（run/arena/batch/health）
src/main/resources/static/index.html   测试台（评分曲线/竞技场/跑批）
tests/e2e/ui-check.mjs                 识图验收（puppeteer DOM/几何断言）
data/golden-prompts.jsonl              金标集 10 条
```

## 技术栈

Java 17 · Spring Boot 4.1 · Spring AI 2.1 · LangChain4j 1.25 · NIM（OpenAI 兼容端点）
