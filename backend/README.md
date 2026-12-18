# backend（一个 Spring Boot，四人分包）

**不要按人名建文件夹交作业。** 代码都进本目录，用包区分所有权，用 PR 合入 `main`。

| 包                              | Owner       | 允许写                 |
| ------------------------------ | ----------- | ------------------- |
| `com.shu.campusbuddy.common`   | A 先建，全组只读使用 | 封套、错误码、Idempotency  |
| `com.shu.campusbuddy.auth`     | A           | 登录、邮箱验证码、JWT、用户资料   |
| `com.shu.campusbuddy.activity` | B           | 活动、报名锁、候补、签到、收藏     |
| `com.shu.campusbuddy.reco`     | C           | 推荐与降级、埋点、权重配置接口     |
| `com.shu.campusbuddy.credit`   | D           | 信用流水、通知、敏感词、举报、后台统计 |

JDK 25、Spring Boot 3.5.16、MySQL 8、Redis 7。契约：`../contracts/openapi.yaml`。

A–D 四个包都已实现：A 是学校邮箱验证码、首次设置本平台密码、工号密码登录、微信 `code` 预览、JWT 刷新、`/users/me`、兴趣标签、脱敏主页、封套与幂等；B 是活动发布与编辑、检索、报名锁、候补递进、签到、结束、收藏；C 是推荐召回与六因子打分、理由、埋点、权重配置、降级；D 是信用流水、站内信、评价、举报、敏感词、后台审核与看板。报名和发布接口加了 `com.shu.campusbuddy.auth.RequireCampusBound` 后，未绑定学号会返回 40300，文案包含「先绑定学号」。当前用户用 `AuthContext.require()`，角色只认 JWT。

表结构按模块分版本：`V1__a_user.sql`（A）、`V2__b_activity.sql`（B）、`V3__c_reco.sql`（C）、`V4__d_credit_ops.sql`（D）。新增表继续往后排版本号，不要改已经合入的迁移。

```bash
./mvnw -q test
./mvnw spring-boot:run
```

Windows：`mvnw.cmd -q test`。单测用 H2，不连真实邮箱和微信。从 `backend/` 启动时会读取上一级 `.env`，且不会覆盖已经存在的环境变量。`JWT_SECRET` 必须是 32 位以上，不能是 `secret`。

`SPRING_DATA_REDIS_HOST` 留空时，验证码限额存在本机内存。设成 `127.0.0.1` 后走 Redis，键前缀是 `cb:a:otp:`。`MAIL_USERNAME` 和 `MAIL_PASSWORD` 都填上才会发信；没配邮件时发码返回 50000，验证码不会写进日志。`DEMO_CAMPUS_ID` 和 `DEMO_PASSWORD` 都有值时，启动会补一个 `affiliation=DEMO` 的密码账号，方便答辩。这两个值不要提交。后端起来之后可以跑 `python scripts/demo_login.py`，它只打印用户编号和昵称，令牌写到 `backend/.demo-session.json`。

## 接口文档与 Redis 键前缀

- **Knife4j**：`pom.xml` 已列入 `knife4j-openapi3-jakarta-spring-boot-starter`，默认关闭（D4）。本地查看接口文档时，启动前设置 `KNIFE4J_ENABLED=true`，访问 `http://127.0.0.1:8080/doc.html` 或 `/v3/api-docs`。`Knife4jCoverageTest` 会断言契约 29–33、36–42 中属于 D 的路径全部出现在生成的文档里。不需要演示文档时保持关闭。
- **Redis 键前缀**：`cb:a:otp:<sha256(campusId)>`（A 的邮箱验证码）、`cb:c:reco:<userId>`（C 的推荐缓存）。D 的写入限流目前是单进程内存窗口；以后接入 Redis 时统一用 `cb:d:rl:<action>:<userId>`。所有键都必须带模块前缀和 TTL。Redis 不可用时，验证码回退到本机内存，推荐回退到热度榜，不能把缓存故障变成接口 500。
