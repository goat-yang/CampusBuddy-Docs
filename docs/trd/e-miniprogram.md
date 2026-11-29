# 子 TRD E｜微信小程序

负责人：lewubai

| 项   | 内容                          |
| --- | --------------------------- |
| 责任  | E（小程序前端）                    |
| 预估  | 2400 行                      |
| 技术  | 原生小程序、Vant Weapp、统一 request |
| 所有权 | 学生端全部页面、订阅消息授权、apiBase 分环境  |

页面：首页推荐流、活动列表与筛选、详情、发布表单、报名、我的报名/我的发布、消息、个人中心、登录（学号/工号 + 本平台密码；首次学校邮箱验证码）。微信登录仅作预览，未绑学号不能报名发布。请求带 JWT，401 跳登录，错误用接口 `message`。不在前端判断能否报名。登录文案不得写成“统一认证密码”。

部署：默认在微信开发者工具预览，真机扫码调试，详情勾选不校验合法域名，`apiBase` 指向电脑局域网 IP 或云主机上的同一后端。域名备案完成后，再配置 request 合法域名并提交审核。步骤见 [部署说明](../13-deployment.md)。

验收：发布不超过 5 步、报名不超过 3 步；与网页用同一测试账号能看到同一条活动。

## 信息架构（静态原型范围）

五个 tab：首页、我的活动、发布、消息、我的。「我的活动」放在首页与发布中间，承载「我的报名 / 我的发布」两个分段，数据从「我的」页挪来，不在两处重复展示；首页同时承载推荐流与检索（关键词、类型、校区、排序），不再单设「活动」tab；二级页面从 tab 进入，登录后才能报名与发布。

| 层级 | 页面 | 路径 | 入口 | 主要接口 |
| --- | --- | --- | --- | --- |
| tab | 首页（推荐 + 检索） | `pages/index/index` | 启动页 | `/reco/for-you`、`/activities`、`/reco/event` |
| tab | 我的活动（我的报名 / 我的发布） | `pages/enrollments/enrollments` | 底部「我的活动」 | `/users/me/activities`（`role=enrolled\|published`） |
| tab | 发布活动（五步） | `pages/activity/publish` | 底部「发布」 | `/activities`、`/files/image` |
| tab | 消息 | `pages/message/message` | 底部「消息」 | `/notifications` |
| tab | 我的 | `pages/mine/mine` | 底部「我的」 | `/users/me`、`/users/me/credit/logs` |
| 二级 | 活动详情 | `pages/activity/detail` | 推荐流 / 检索结果 | `/activities/{id}`、`/reco/reasons/{id}` |
| 二级 | 报名（三步） | `pages/activity/enroll` | 详情「立即报名」 | `/activities/{id}/enroll` |
| 二级 | 登录 / 绑学号 | `pages/login/login` | 401、报名或发布前置 | `/auth/login`、`/auth/otp/send` |

原型先用静态假数据点通全部页面，假数据字段名严格取自 `contracts/openapi.yaml`（例如 `remainCount`、`reason`、`degraded`），不造 `leftNum` 之类的字段。静态原型不判断能否报名、不算信用和推荐分。

## 主路径

```mermaid
flowchart LR
  S[启动] --> L{已登录?}
  L -->|否| LG[登录 / 首次邮箱验证码]
  L -->|是| H[首页推荐流]
  LG --> H
  H --> D[活动详情]
  D --> E[报名三步]
  E --> R[成功 / 候补 / 错误文案]
  H --> P[发布五步]
  P --> A[提交审核]
```

报名 ≤3 步：确认活动 → 填写留言 → 查看结果。发布 ≤5 步：类型 → 时间地点 → 人数 → 描述标签 → 提交审核。

## 错误态与降级文案

| code | 场景 | 端上文案 |
| --- | --- | --- |
| 40001 | 参数或邮箱域错误 | 指出字段，如「请使用学校邮箱验证码」 |
| 40100 | 未登录或过期 | 清 token，跳登录页 |
| 40300 | 未绑定学号 | 「先绑定学号才能报名 / 发布」 |
| 40902 | 重复报名 | 「你已经报名过这场活动」 |
| 40903 | 已满员 | 「已满员，可加入候补」 |
| 40904 | 时间冲突 | 用接口 `message` 里的冲突活动标题 |
| 42900 | 重发验证码 / 发布上限 | 「请稍后再试」 |
| — | `degraded=true` | 显示「按热度排序」小标记，不 toast 失败 |

业务判断只认 HTTP 200 且 `code === 0`；写操作带 `Idempotency-Key`。推荐曝光用 `batchId` 上报 `EXPOSE` / `CLICK` / `SIGNUP`。

## 产物与归档

- 本文件的 Mermaid 是流程真源；截图放 `docs/diagrams/e-mp-prototype/`，只在 `docs/diagrams/README.md` 加索引行，不复制第二份图。
- 视觉：蓝灰工具风，主色 `#185FA5`；与 F 确认 Element Plus 主题色后同步为同一支蓝。
- 走查表：发布 ≤5 步、报名 ≤3 步、字段名与 OpenAPI 一致、无「统一认证密码」文案、真机 `apiBase` 不用 localhost。
