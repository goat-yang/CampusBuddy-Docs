# web（Owner F）

Vue 3 + Vite，两个入口共用一套 API 客户端与共享组件：

- `apps/portal` 师生 Web，默认 5173
- `apps/admin` 运营后台，默认 5174，只认 `role=ADMIN`

设计说明见 [docs/19-web-design.md](../docs/19-web-design.md)，字段以 [contracts/openapi.yaml](../contracts/openapi.yaml) 为真源，行为以 [docs/04-api-contract.md](../docs/04-api-contract.md) 为准。

## 启动

Node 18 以上（团队统一 20 LTS），命令都在 `web` 目录执行：

```bash
npm install
npm run dev:portal
npm run dev:admin
```

构建：

```bash
npm run build:portal
npm run build:admin
```

`dev:portal` 打开 http://localhost:5173 ，`dev:admin` 打开 http://localhost:5174 。首次拉取代码后需要先执行 `npm install`；`web/.npmrc` 已把 registry 指向 `https://registry.npmmirror.com/`，无需改动全局 npm 配置，要用官方源时在命令后加 `--registry=https://registry.npmjs.org/` 覆盖。构建产物落在 `apps/portal/dist` 与 `apps/admin/dist`，已被 `.gitignore` 排除。

## 环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `VITE_USE_MOCK` | 未设置时视为开启 | 设为 `false` 才发真实请求 |
| `VITE_API_BASE` | `/api/v1` | 真实后端基础地址，结尾斜杠会被去掉 |
| `VITE_MOCK_DEGRADED` | 未设置 | 设为 `true` 时推荐接口始终返回 `degraded=true`，用于演练降级 |
| `VITE_MOCK_DELAY` | `160` | mock 响应基础延迟毫秒数 |

在 `web` 目录新建 `.env.local` 覆盖即可，例如：

```bash
VITE_USE_MOCK=false
VITE_API_BASE=http://localhost:8080/api/v1
```

## 演示账号

- 学生端：`20250001`、`20250002`、`20250003`，密码均为 `campusbuddy`；也可用学校邮箱验证码 `123456`（仅 `shu.edu.cn` 域）
- 运营后台：`admin` / `admin123`，从 5174 端口登录

三个学生账号对应不同的昵称、学院与信用分，便于演示切换账号；登录页与头部退出后都会回到 `/login`，已登录状态下也可以直接打开 `/login` 换号。

演示数据全部虚构，页面页脚与看板均有“演示数据，非真实校园运营结果”声明。

## 目录

```text
web/
  .npmrc          registry 指向 npmmirror，全局 npm 配置不受影响
  package.json    两个入口的 dev/build 脚本与依赖
  shared/
    api/          client.js（封套解析、鉴权、幂等键、401 事件）、endpoints.js、mock.js、mock-data.js
    components/   活动卡片、状态徽标、信用徽标、分页、弹窗、空状态、骨架屏、提示容器、渐变球
    stores/       auth（登录态与角色）、toast（全局提示）
    styles/       base.css 设计令牌与基础类
    utils/        format.js（文案映射与时间格式）、tags.js（标签库）
  apps/portal/    登录、首页、列表、详情、发布、个人中心、用户主页、举报进度
  apps/admin/     登录、审核、用户、举报、推荐参数、看板、日志
```

## 约定

- 成功只认 HTTP 200 且 `code === 0`，其余按失败处理；错误文案取 `code` 映射，不直接展示 HTTP 文本。
- `HTTP 401` 或 `code === 40100` 清空令牌并跳登录，回跳地址写入 `redirect`。
- 写操作自动带 `Idempotency-Key`，同一操作重试复用同一个键。
- 字段名只使用契约里的：`remainCount`、`enrollNum`、`enrollDeadline`，时间格式 `yyyy-MM-dd HH:mm:ss`。
- 前端不实现报名超员、信用计算与推荐打分；按钮可点性、余量与倒计时都只是提示，最终以接口返回为准。
- 全站无外部图片、无外部字体、无 UI 框架；图表为手写 SVG。

## mock 覆盖

- 报名成功并扣减余量；取消报名释放名额
- 满员返回 40903，重复报名返回 40902，与已报名活动时间冲突返回 40904
- 推荐降级返回热度兜底，页面不报错
- 标题命中敏感词、时间与人数不合规返回 40001
- 学校邮箱域之外发码返回 40001，60 秒内重发返回 42900
- 后台审核、调分、举报处理、推荐权重校验均有对应状态变更
