# Blueprint / Signature（批次 1 随仓落盘，spec-to-repo 合同）

## BLUEPRINT — Prompt Forge：双框架 agentic 提示词优化 Agent

### §1 成功判据
- SC1 一条烂 prompt 进，≤5 轮出带逐轮评分曲线的优化结果，分数可量化提升
- SC2 routing 正确分类 4 类输入并应用不同评估权重（批次 2）
- SC3 Spring AI 与 LangChain4j 同题对跑，产出双栏对比报告（批次 3）
- SC4 竞技场：原 vs 优化后 LLM-as-judge 盲评，胜率量化（批次 2）
- SC5 防失控：轮数上限/倒退即停/单例异常不炸整场

### §2 设计原则
- evaluator-optimizer 为主干（官方示例五痛点全修：轮数上限/量化评估/反馈结构化/防雪球/final 取最优）
- 只信总分做终止判断（实测子维度 ±1 抖动）
- 双框架对等实现，共享评估器与提示词资产，变量隔离在框架编排
- 测试台/识图验收沿用 ragent 模式

### §3 流程全图
| 阶段 | 输入 | 输出 | 失败路径 |
|---|---|---|---|
| 评估基线 | 原始 prompt | PromptEvaluation | 解析失败记零分继续 |
| 优化轮 | prompt + 上轮评估 | 新 prompt | 输出剥围栏 |
| 评估轮 | 新 prompt | 分数/verdict | 解析失败记零分（判倒退停） |
| 汇总 | 全轮次 | ForgeReport（final 取历史最高分） | — |

### §4 批次
1. 单框架跑通：评估器+优化循环+REST ✅ 本批
2. 路由（4 场景维度权重）+ 竞技场 judge
3. LangChain4j 对跑链 + 双栏报告 + 金标集（10 条）指标
4. 测试台 UI + 识图验收 + README

### §5 验收
- 批1：POST /forge/run 一条烂 prompt → 轮次≥1、finalScore>originalScore、stopReason 合法
- 批2：不同场景的 prompt 得到不同维度权重与优化策略
- 批3：同题双框架跑批 → 双栏曲线 + 一致性数字
- 批4：识图 15 项断言全绿

### §6 范围锁
- 不做流式 SSE、不做多用户/鉴权、不做提示词历史存储、不接图像模型

### §7 决策点（已定）
- A 独立仓库 prompt-forge ✅ / B 全走 NIM qwen4 ✅ / C 金标 10 条 ✅ / D 单文件测试台 ✅

## SIGNATURE — what makes this repo not-a-template

**Persona:** 写 prompt 靠感觉的 Java 开发者——「我的 prompt 到底比原来好多少，没人给数字」。
**Complaint (verbatim):** "44k 星的优化器点一下按钮就完事，改没改好全靠感觉。"
**Design DNA（后端实验模块，技术参数代行视觉参数）:**
- 六维度 0-60 量化分是唯一主语；只信总分，子维度只展示
- final 永远取历史最高分版本，轮次报告保留完整评分曲线
- 评估温度 0.3 / 改写温度 0.7——稳定性与创造性分账管理
**Signature Move:** 「评分曲线即报告」——每个接口/UI/文档里的优化结果都以逐轮分数序列呈现，不允许只给最终版。
**Signature lands at:** ① ForgeOrchestrator 轮次记录 ② ForgeReport.rounds ③ 测试台评分曲线（批次 4）
**Excluded defaults:** 拒绝单发 LLM 调用套 UI（44k★ 模式）、拒绝无上限递归、拒绝 final 取最后版本。
