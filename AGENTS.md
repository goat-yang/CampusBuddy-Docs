# CampusBuddy：开发 Agent 规范

A 的鉴权、B 的活动与报名、C 的推荐、D 的信用与后台均已实现，接口以 `contracts/openapi.yaml` 为准。小程序与 Web 仍在开发。**按下面顺序读，不要跳过契约直接写 DTO。**

1. [contracts/AGENT_CONTRACT.md](contracts/AGENT_CONTRACT.md)
2. [contracts/openapi.yaml](contracts/openapi.yaml)（字段、类型、枚举、HTTP/`code` 真源）
3. [docs/04-api-contract.md](docs/04-api-contract.md)（行为与状态机）
4. 自己的子 TRD 与 [docs/17-weekly-board.md](docs/17-weekly-board.md) 本周格子
5. README、docs/10-baseline-and-batches.md、docs/08-engineering-standards.md

代码与现状如实报告，不把计划写成已上线能力。不要按人名建目录。只改自己 Owner 的路径。

## 所有权和调用

A 用户/JWT/RBAC；B 活动与报名状态机（唯一名额与冲突规则）；C 推荐流水线；D 信用流水、通知、风控与后台接口；E 小程序；F Web 用户端与管理后台。前端不实现业务规则。推荐降级由 C 提供开关，D 提供 Redis 基础设施。不复制报名超员逻辑，不另造一套信用计算公式。

公共字段以 [接口契约](docs/04-api-contract.md) 为准。接口变更先改契约和相邻模块，再改实现。学号、手机号、真实报名名单不进公开仓库。

## 真实性与数据

并发报名以 Redis 原子扣减 + 数据库唯一索引为准，前端倒计时不能当名额真值。信用分只能追加流水，禁止直接 UPDATE 分数。未审核通过的活动不得进入推荐与公开列表。演示造数不能写成真实校园运营结果。

## 安全与 Debug

按工程规范做对象级授权、参数化查询、敏感词前置拦截、限流。密钥不进文档示例的可复制值，日志只记录 requestId、userId 哈希、阶段、状态、耗时。日志不得保留验证码、JWT、完整手机号或学号。

## 每次提交

检查 staged diff；接口/行为变化同步契约、子 TRD 和正反例说明。一个 PR 只做一件可验收的事。代码与文档都在本仓库提 PR。公开仓库排除问卷回执、.env、私人记录。提交信息不要带 Cursor 或其他工具的 Co-authored-by。
