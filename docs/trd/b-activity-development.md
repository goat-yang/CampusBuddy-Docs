# 成员 B｜开发、接口联调与演示

## 接入基线

B 依赖 A 的鉴权、用户与标签字典、公共封套、JDBC、Lettuce 和 Flyway。当前 B 分支的空工程 POM 尚未包含这些能力。可独立验证的 A 基线是本地 Git 对象 `cf6e7c7`。

以下 Windows PowerShell 操作从仓库根目录执行。在 `backend/target/b-local/` 建立隔离副本，把 B 文件加到 A 基线中。原工作区的源码和 Git 分支保持原样。

```powershell
$backend = & .\docs\trd\b-activity-local.ps1
Set-Location -LiteralPath $backend
.\mvnw.cmd -B -ntp test
```

启动后端前，准备一个空的本地联调 MySQL schema 和拥有该 schema 建表权限的账号。Flyway 执行 A 的 V1 与 B 的 V2。下面的输入只进入本次终端进程。Redis 默认连接 `127.0.0.1:6379`，也可设置 `CAMPUSBUDDY_ACTIVITY_REDIS_URI`。

如需在现有 `MySQL84` 服务中新建独立测试库，从仓库根目录用有建库权限的本机账号执行 [测试库初始化 SQL](b-activity-test-schema.sql)。脚本要求目标库名尚未使用，Flyway 负责建表。首次运行也可以指向另一个已预先创建的空测试库。

```powershell
$schemaUser = Read-Host '输入有建库权限的本机账号'
Get-Content -Raw -Encoding utf8 -LiteralPath .\docs\trd\b-activity-test-schema.sql |
    & 'D:\software\MySQL\bin\mysql.exe' --host=127.0.0.1 --port=3306 --user=$schemaUser --password
```

```powershell
$env:SPRING_DATASOURCE_URL = Read-Host '输入联调用 JDBC URL'
$env:MYSQL_USER = Read-Host '输入联调数据库账号'
$env:MYSQL_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host '输入联调数据库密码' -AsSecureString)).Password
$env:JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:CAMPUSBUDDY_ACTIVITY_IMAGE_DIR = Join-Path $PWD 'target/activity-images'
$env:CAMPUSBUDDY_ACTIVITY_DEMO_ENABLED = 'true'
.\mvnw.cmd spring-boot:run
```

启动后访问 [活动联调演示](http://localhost:8080/activity-demo/index.html)。页面使用当前后端的响应。查看草稿和报名等操作前，通过 A 的登录流程取得真实 access token。页面的「生成示例」会填入合成跑步活动、已初始化的跑步标签和相对当前时间的北京时间。

## API 冒烟示例

下例假定 `$accessToken`、`$activityId` 来自 A 登录和活动创建。每个不同写操作生成新 UUID。网络重试复用原 UUID 和原请求体。

```powershell
$api = 'http://localhost:8080/api/v1'
$read = @{ Authorization = "Bearer $accessToken" }
$write = @{ Authorization = "Bearer $accessToken"; 'Idempotency-Key' = [guid]::NewGuid().ToString() }
Invoke-RestMethod "$api/users/me/activities?role=published" -Headers $read
Invoke-RestMethod "$api/activities/$activityId" -Headers $read
$enroll = @{ Method = 'Post'; Headers = $write; ContentType = 'application/json'; Body = '{"applyMsg":"课程联调"}' }
Invoke-RestMethod "$api/activities/$activityId/enroll" @enroll
```

| 场景 | 入口 |
| --- | --- |
| 草稿、发布、编辑、下架 | `POST /activities` 带 `status=DRAFT/PENDING`、`PUT /activities/{id}` 和 `PATCH /activities/{id}/offline` |
| 查询活动 | `GET /activities`、`/activities/{id}`、`/activities/hot` 和 `/users/me/activities?role=published/enrolled` |
| 封面或其他图片 | `POST /files/image` 的 multipart `file`。校验类型、字节数和像素数，去除原文件名和元数据，最长边缩至 1600 像素后保存 JPEG。 |
| 报名、审批、取消和名单 | `POST/DELETE /activities/{id}/enroll`、`GET /activities/{id}/enrollments` 和 `POST /enrollments/{id}/audit` |
| 签到、结算、收藏 | `POST /activities/{id}/sign`、`POST /activities/{id}/finish`、`POST /favorites/{id}` 和 `GET /favorites` |

## 演示流程与依赖

1. 发起人创建合成草稿，再把状态改为 `PENDING` 后保存。检查「我的发布」可见，公开列表不显示。
2. D 的审核 Controller 接入 `ActivityLifecycle.auditPublication` 后，管理员可审核为 `SIGNUP`。当前 A+B 副本可验证审核服务和 B 的 HTTP 接口，D 的公开审核入口仍需接入。
3. 换已绑定的报名账号，占最后一席后查看成团与余量。再换账号验证候补。占位账号取消后，候补者递补。发起人可看名单。
4. 时间推进后检查状态流转、签到和逐人结算。自动化测试通过固定时钟完成这一步。

独立删除、分类维护与字典、周期管理、签到码签发及 CSV 导出已有 B 的服务和数据操作。公开路由等待共享契约批准。CSV 省略联系方式、学号和自由文本，昵称防护公式注入。测试专用入口仅存在于测试类路径且要求测试 profile。

候补由 `campusbuddy.activity.waitlist-enabled` 控制，默认开启。发布上限默认每天 3 条。B 可通过 `campusbuddy.activity.local-blocked-words` 配置本地拦截词。D 的统一词库、信用门槛、通知和流水接入尚待完成。B 的业务事件供 D 在事务提交后按业务键去重处理。图片目录、公开地址前缀和 Redis 配置均支持按环境设置。

## 测试

默认使用 H2 的 MySQL 兼容模式和 Redis 测试替身。HTTP 用例使用 A 的 JWT 签发器和生产过滤器，使用并行线程争抢数据库行锁。除 MockMvc 用例外，测试还通过 Tomcat 的真实本机端口验证整条活动流程及超限上传，从而覆盖 multipart 预解析的失败路径。

在验证副本中可运行真实 Memurai。测试键有独立前缀和 TTL。

```powershell
$env:B_ACTIVITY_TEST_REDIS = 'redis://127.0.0.1:6379'
.\mvnw.cmd -B -ntp -Dtest=ActivityApiTest test
```

若要同时测试本机 MySQL，准备全新的 `campusbuddy_b_test` 或 `campusbuddy_b_test_编号` schema，再设置 `B_ACTIVITY_TEST_JDBC_URL`、`B_ACTIVITY_TEST_MYSQL_USER` 和 `B_ACTIVITY_TEST_MYSQL_PASSWORD`，运行同一条命令。测试保留合成账号、活动、报名及变更历史。使用新的测试 schema 重跑，可以隔离开发和演示数据。

### 本次验收

在 A 基线加 B 的隔离副本中，用 Java 25、Maven Wrapper 3.9.16、独立 MySQL 8.4.13 和本机 Memurai 运行 `test`。31 项测试全部通过，其中 B 有 16 项，覆盖最后一席竞争、跨活动冲突、并发重放和取消、递补、定时重复、签到以及 CSV 授权。真实 HTTP 测试复现并修复了超限上传在 Controller 选择前被拒绝时返回 `50000` 的问题，现返回 HTTP 400 / `40001`。随后用 `spring-boot:run` 启动并验证登录、创建草稿、修改并提交、查询和下架。现有 MySQL 服务的库和表未被改动。
