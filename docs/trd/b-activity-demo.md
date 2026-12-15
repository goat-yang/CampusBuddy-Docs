# 成员 B 模块演示说明

本演示台是 M2 活动发布管理和 M4 报名成团的本地工具。使用独立的 `campusbuddy_b_demo` 数据库和真实后端接口。接口台直接读取项目的 OpenAPI，按活动管理、报名管理分组，支持参数、请求示例、响应定义和浏览器发请求。项目当前没有已配置的 Swagger UI 或 Knife4j，本演示台沿用既有 Spring Boot 与静态页面。

## 访问与登录

- [演示台 · http://127.0.0.1:8081/activity-demo/index.html](http://127.0.0.1:8081/activity-demo/index.html)
- [成员 B OpenAPI · http://127.0.0.1:8081/activity-demo/contract.json](http://127.0.0.1:8081/activity-demo/contract.json)
- [Postman / Apifox 可导入集合](b-activity-demo.postman_collection.json)

在页面输入启动时设置的本地演示密码，页面会分别调用 A 的 `POST /api/v1/auth/login`，用 `CAMPUS_PASSWORD` 模式取得五个账号的 access token。令牌仅存放在当前标签页内存。也可在接口台用已有令牌进行单账号调试。

| 账号 | 演示角色 |
| --- | --- |
| `BDEMOHOST` | 顾同学 · 主活动发起人 |
| `BDEMOADMIN` | 审核员 · 审核与控制演示时钟 |
| `BDEMOLIN`、`BDEMOZHOU`、`BDEMOCHEN` | 三位普通用户 |

Postman 或 Apifox 导入集合后，在**本地变量**填写 `baseUrl` 和 `password`，先运行「演示会话」，再运行「15 步业务流程」。可在任一步骤后发送「数据库快照」请求。录制或共享集合前清空密码、令牌和签到码变量。
浏览器流程和集合使用同一个时钟。请先完成其中一套，再开始另一套。

## 初始化与 Windows 启动

1. 用已授权的本机 MySQL 账号执行 [演示库建库 SQL](b-activity-demo-schema.sql)，准备一个仅有该库权限的数据库账号。保留开发库和现有数据。
2. 从仓库根目录建立已验证过的 A+B 隔离副本。源码分支缺少 A 的共享鉴权与依赖时，脚本从本地 Git 对象 `cf6e7c7` 读取 A 基线，实际应用代码仍使用当前 B 文件。

```powershell
$backend = & .\docs\trd\b-activity-local.ps1
Set-Location -LiteralPath $backend
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = '8081'
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://127.0.0.1:3306/campusbuddy_b_demo?serverTimezone=Asia/Shanghai'
$env:MYSQL_USER = Read-Host '仅拥有演示库权限的 MySQL 账号'
$env:MYSQL_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host '该账号密码' -AsSecureString)).Password
$env:JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:CAMPUSBUDDY_ACTIVITY_DEMO_ENABLED = 'true'
$env:CAMPUSBUDDY_ACTIVITY_DEMO_TOOLS_ENABLED = 'true'
$env:CAMPUSBUDDY_ACTIVITY_DEMO_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host '演示密码，12–64 字符' -AsSecureString)).Password
$env:CAMPUSBUDDY_ACTIVITY_DAILY_PUBLISH_LIMIT = '30'
$env:CAMPUSBUDDY_ACTIVITY_REDIS_URI = 'redis://127.0.0.1:6379'
$env:CAMPUSBUDDY_ACTIVITY_REDIS_PREFIX = 'campusbuddy:activity:demo'
.\mvnw.cmd spring-boot:run
```

Flyway 迁移后，启动器运行 [演示数据 SQL](../../backend/src/main/resources/activity-demo-tools/demo-data.sql)。初始样本包含周末自习 **1/8 报名中**、操场慢跑 **2/3 即将满员**、食堂拼桌 **2/2 并有 1 位候补**、校园散步 **已结束**。脚本重跑会补齐缺少的固定样本，保留历史与已发生的操作。要恢复原始四个样本，使用全新的独立 MySQL 实例或专用空库。数据文件没有密码，启动器只为指定的演示账号写入 BCrypt 密码哈希。

时钟推演、审核、签发签到码、数据库快照和 CSV 通过 `/api/local/activity-demo/*` 调用 B 的真实服务。工具要求同时启用两个演示开关、绑定 `127.0.0.1`、使用独立演示库并以演示账号登录。当前公共 OpenAPI 与 F 的前端保持原样。

## 完整操作顺序

登录后点击 **业务流程 → 执行下一步**。每一步可单独回看 HTTP 方法、URL、幂等键、请求体、HTTP 状态、统一响应封套、活动人数、报名状态和审计历史。选「运行剩余步骤」可自动播放。数据库区域可展开原始前后快照。「开始新一轮」会创建新的流程活动，保留已有演示历史。

| 步骤 | 检查内容 |
| --- | --- |
| 1 创建草稿 | 发起人提交 `DRAFT`，新活动占位数为 0。 |
| 2 编辑草稿 | 修改活动标题和集合说明，前后快照中标题变化，状态保持 `DRAFT`。 |
| 3 发布 | 发起人提交后为 `PENDING`，审核员批准后为 `SIGNUP`，此时发起人占 1 席。 |
| 4 普通用户查询 | 林同学查看公开列表与详情，数据库无变化。 |
| 5 报名 | 林同学为 `APPROVED`，正式人数变为 2。 |
| 6 重复报名 | 使用不同幂等键重复请求，预期 HTTP 409 / `40902`，人数保持 2。 |
| 7 报满 | 周同学报名后，正式人数为 3，余位为 0。 |
| 8 候补 | 陈同学进入 `WAITLIST`，正式人数保持 3。 |
| 9 取消 | 林同学变为 `CANCELED`，取消响应返回递补用户。 |
| 10 查看递补 | 陈同学查询自己的活动详情为 `APPROVED`，仍是 3/3。递补是在第 9 步同一个事务完成的。 |
| 11 查看名单 | 发起人看到已取消和已通过记录。 |
| 12 审批 | 使用单独的需确认活动。林同学由 `APPLYING` 转为 `APPROVED`，审批前后快照显示占位变化。 |
| 13 签到 | 审核员推进主活动至开始，发起人签发短期签到码，陈同学本人签到。 |
| 14 结束 | 推进至结束并确认陈同学到场。陈同学为 `DONE`，其他未标记者保留 `UNSETTLED`。 |
| 15 导出 | 发起人下载 UTF-8 CSV，数据库不会因导出而改变。 |

## 常见错误

| 现象 | 处理方式 |
| --- | --- |
| 页面可打开，完整演示登录或快照返回 404 | 检查 `CAMPUSBUDDY_ACTIVITY_DEMO_TOOLS_ENABLED=true`，并确认正在访问 8081 的独立实例。 |
| 启动拒绝 demo 数据库 | 使用 `jdbc:mysql://127.0.0.1:<port>/campusbuddy_b_demo`，并显式设置 `SERVER_ADDRESS=127.0.0.1`。 |
| 401 / 40100 | 用本机演示密码重新登录。从 Postman 执行时先跑完整「演示会话」。 |
| 403 / 40300 | 确认请求使用的身份。审核与时钟使用审核员，名单和签到码签发使用发起人或管理员，签到使用本人。 |
| 409 / 40902 | 若发生在第 6 步，这是预期结果。使用原幂等键的网络重试可能返回首次结果。 |
| 409 / 40903 或 40904 | 检查余位、候补开关和同一用户的其他活动时间。运行前先在接口台看详情。 |
| 500 / 50000 名额服务不可用 | 检查 Memurai 服务与 `CAMPUSBUDDY_ACTIVITY_REDIS_URI`，然后重试当前步骤。 |
| 下载的 CSV 显示中文乱码 | 页面下载包含 UTF-8 BOM。直接从 HTTP 客户端另存时，使用 UTF-8 导入表格。 |

## 本次验证

在 Windows 原生 MySQL 8.4.13 和本机 Memurai 上，31 项后端测试全部通过。以当前页面的流程脚本向运行中的本地实例发送真实 HTTP 请求，15 步全部通过，集合中的 30 个请求也通过同一实例的 API 验证。数据库快照确认活动满员时为 3/3，取消请求在同一事务递补，签到后存在签到时间，结束时已确认记录为 `DONE`。CSV 返回表头和四条名单历史。

[完整录屏脚本](b-activity-demo-video.md)
