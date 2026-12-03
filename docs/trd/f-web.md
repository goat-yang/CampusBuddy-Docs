# 子 TRD F｜Web 用户端、管理后台、测试与部署

负责人：3099276887

| 项 | 内容 |
| --- | --- |
| 责任 | F（Web 前端 / 测试） |
| 配套 | 测试文档、部署文档、演示视频 |
| 技术 | Vue 3、Vite、Pinia、vue-router、自研 CSS（无 UI 框架）、手写 SVG 图表、Docker Compose、Nginx |
| 所有权 | 网页用户端、管理后台、编排部署、用例与演示 |

页面清单、路由、设计令牌与数据层约定见 [Web 设计说明](../19-web-design.md)。以下只记责任与验收。

用户端：学号/工号登录（首次学校邮箱验证码，之后本平台密码）、列表搜索、详情、报名、个人中心、消息。登录页不得要求学校统一认证密码。后台：审核工作台、用户管理、举报、推荐参数表单（调 C 的 config 接口，提交前校验权重和为 1）、数据看板、操作日志。

部署：Compose 启动 mysql、redis、api、nginx。网页用浏览器打开 IP 或域名即可。与小程序共用该 API。备案属于加分项，不阻塞第 9 周联调。见 [部署说明](../13-deployment.md)。

验收：干净环境按手册冒烟；看板数字与 `/admin/stats` 一致；演示含成功报名、满员、敏感词拦截。

## 接口清单（F2）

路径前缀统一 `/api/v1`，字段与 `operationId` 以 [openapi.yaml](../../contracts/openapi.yaml) 为准。以下只列两个入口实际调用的接口。

用户端：

- 登录与资料：`sendOtp`、`login`、`refreshToken`、`getMe`、`updateMe`
- 兴趣与主页：`getMyInterests`、`updateMyInterests`、`getPublicProfile`
- 活动浏览与发布：`listActivities`、`listHotActivities`、`getActivity`、`createActivity`、`updateActivity`、`offlineActivity`、`uploadImage`
- 报名与名单：`enrollActivity`、`cancelEnroll`、`listEnrollments`、`auditEnrollment`、`signActivity`、`finishActivity`、`listMyActivities`
- 推荐与埋点：`recoForYou`、`recoReasons`、`recoSimilar`、`recoEvent`、`recoRefresh`
- 信用与消息：`listMyCreditLogs`、`getCreditRule`、`listNotifications`、`readNotification`、`subscribeNotifications`
- 收藏、评价与举报：`favoriteActivity`、`listFavorites`、`createReview`、`listActivityReviews`、`createReport`、`getMyReport`

管理后台：

- 审核：`adminPendingActivities`、`adminAuditActivity`
- 用户：`adminListUsers`、`adminPatchUserStatus`、`adminPatchUserCredit`
- 举报：`adminListReports`、`adminPatchReport`
- 推荐参数：`adminGetRecoConfig`、`adminPutRecoConfig`
- 看板：`adminStatsOverview`、`adminStatsActivityType`、`adminStatsCredit`
- 日志：`adminLogs`

看板的数字只来自 `adminStats*` 三个接口，前端不做汇总、累加或二次计算。`recoCandidates`、`recoInvite` 本期页面不调用，保留给后续迭代；`getHealth` 只用于部署冒烟，不由页面调用。

发起人口径：人数含发起人，发起人不需要另行报名。详情页对发起人显示「你发起的活动」并链到我的发布，不出现报名与取消；发布表单写明人数含发起人；我的发布名单标注发起人且不提供移出。
