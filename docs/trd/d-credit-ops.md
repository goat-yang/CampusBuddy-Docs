# 子 TRD D｜信用、通知、风控、后台统计

负责人：cyyy135

| 项 | 内容 |
| --- | --- |
| 责任 | D（后端） |
| 配套 | Knife4j 接口文档 |
| 技术 | 流水表、定时任务、敏感词、Redis 限流与缓存 |
| 所有权 | 信用、站内信/订阅消息、举报、敏感词、后台审核/用户/看板/日志、Redis 约定 |
| 接口 | 契约 29–33、36–42（推荐配置除外，归 C） |

信用流水、初始分、加减分和发布报名限制是 P1，十周要交付，排在登录、发布、报名和热门列表之后。确认到场 +2；开始前 2 小时内取消 -5；确认未到场 -10。低于 60 禁发布，低于 40 禁报名。调分只追加流水。逾期未确认保持待结算，不加分也不扣分，不能按全部到场处理。敏感词 5 分钟内热更新。通知失败不影响报名事务。

验收：后台驳回后前台立即不可见；Knife4j 覆盖本文路径。

## 实现与接口文档

- 信用流水、站内信、评价、举报、敏感词、后台审核/用户/看板/日志已由 `backend/src/main/java/com/shu/campusbuddy/credit` 实现，建表脚本是 `backend/src/main/resources/db/migration/V4__d_credit_ops.sql`。
- 信用分的权威来源是 `t_credit_record`；`t_user.credit_score` 是同一次调分事务内写入的查询缓存，缓存值必须与流水和一致，任何调分都不能绕过流水。
- C 的 `RecoEvents.Invited` 在邀请事务提交后由 D 转成 `ACTIVITY_INVITE` 站内信；邀请表仍归 C，通知表仍归 D。
- Knife4j 默认关闭（见 [D4](../17-weekly-board.md)）。本地把 `KNIFE4J_ENABLED=true` 后启动，在 `/doc.html` 查看；`Knife4jCoverageTest` 校验本 TRD 的 D 路径均出现在 `/v3/api-docs`。
- Redis 键前缀约定见 `backend/README.md`；D 的写入限流当前是单进程内存窗口，预留前缀 `cb:d:`。
