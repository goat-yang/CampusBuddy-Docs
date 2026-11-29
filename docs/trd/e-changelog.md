# E 模块（微信小程序）变更清单

> 生成时间：2026-11-29 · 分支 `main` · 状态：**未提交**
> 用途：提交说明 / PR 描述底稿。E 模块代码已通过提交前全量复核（见文末）。

## 一、总览

| 项 | 数量 |
| --- | --- |
| 已跟踪文件修改（M） | 14（其中 E 相关 11，非 E 3） |
| 新增未跟踪文件（A） | 70（全部 E 相关） |
| E 模块涉及文件合计 | **81** |
| 代码行数变化（已跟踪部分） | +557 / -67 |

**一句话概括**：完成微信小程序 E 模块从 0 到 1 的**完整静态可点原型**——5 个 tab、11 个页面、4 个公共组件、统一请求层与契约对齐的 mock 数据；不含网络调用（真实接口待后端联调）。

## 二、变更明细（按层分组）

### 1. 核心框架与配置（6 个文件）

| 文件 | 状态 | 内容 |
| --- | --- | --- |
| `miniprogram/app.json` | M | 注册 11 个页面、5 个 tabBar（首页/我的活动/发布/消息/我的）、window 全局样式 |
| `miniprogram/app.js` | M | `globalData.token` / `demoMode`，`onLaunch` 从本地恢复 token |
| `miniprogram/app.wxss` | A | 全局蓝灰工具风样式（布局、卡片、按钮、色值变量） |
| `miniprogram/config.js` | M | `develop / trial / release` 三套 `apiBase`，路径前缀 `/api/v1` |
| `miniprogram/project.config.json` | M | AppID 配测试号 `wx417e7b959d96432c`、编译与调试设置 |
| `miniprogram/README.md` | M | 导入开发者工具、编译、真机预览、静态原型说明 |

### 2. 请求层与数据层（2 个文件）

| 文件 | 状态 | 内容 |
| --- | --- | --- |
| `miniprogram/api/request.js` | A | 统一请求封装：只认 HTTP 200 + `code===0`；401 清 token 并 `reLaunch` 登录页（时间戳节流，1 秒仅跳一次）；写操作自动带 `Idempotency-Key`；11 个错误码映射可执行文案 |
| `miniprogram/api/mock.js` | A | 静态假数据：7 条活动（含延长/嘉定校区）、用户资料、报名、通知、信用流水、兴趣标签、收藏；字段名严格取自 `contracts/openapi.yaml`（`remainCount` / `reason` / `changeScore` 等） |

### 3. 公共组件（4 个组件 × 4 文件 = 16 个）

| 组件 | 路径 | 用途 |
| --- | --- | --- |
| activity-card | `components/activity-card/` | 活动卡片，展示类型/ campus / 时间 / 剩余名额 / 推荐理由，点击进详情 |
| step-bar | `components/step-bar/` | 发布、报名流程的步骤指示条 |
| empty-state | `components/empty-state/` | 列表空态占位 |
| notice-bar | `components/notice-bar/` | 降级提示条，文案固定「按热度排序」 |

### 4. 页面（11 个页面 × 4 文件 = 44 个）

**底部 tab（5 个）**

| 页面 | 标题 | 状态 | 主要交互 |
| --- | --- | --- | --- |
| `pages/index/` | CampusBuddy | M（原页面扩充） | 推荐流 / 检索双模式：校区、搜索、快捷 chip（今晚/运动/自习）、全部类型、排序（时间/热度/信用/距离）；降级标记；消息入口；进详情 |
| `pages/enrollments/` | 我的活动 | A | 我的报名 / 我的发布双分段；进详情 |
| `pages/activity/publish/` | 发布活动 | A | 三步发布向导：表单填写、图片占位、类型/校区/标签选择、重置 |
| `pages/message/` | 消息 | A | 通知列表、已读处理、跳详情；`onShow` 刷新未读数 |
| `pages/mine/` | 我的 | A | 顶部昵称 + 「切换账号 / 绑定学号」行内入口；信用分卡；兴趣标签 / 收藏活动 / 消息设置 / 免责声明 4 张独立卡片 |

**二级页面（6 个）**

| 页面 | 标题 | 主要交互 |
| --- | --- | --- |
| `pages/activity/detail/` | 活动详情 | 详情展示、收藏切换、进报名 |
| `pages/activity/enroll/` | 报名 | 报名向导：留言、步骤切换、提交模拟、返回详情 |
| `pages/mine/credit/` | 信用流水 | 信用分与流水列表 |
| `pages/mine/interests/` | 兴趣标签 | 标签多选（3–10 个）、提交原型演示 |
| `pages/mine/favorites/` | 收藏的活动 | 收藏列表、进详情 |
| `pages/login/` | 登录 | 密码/验证码切换、发送验证码、登录、微信登录 |

### 5. 资源与文档（8 个）

| 文件 | 状态 | 内容 |
| --- | --- | --- |
| `miniprogram/assets/tabbar/*.png`（10 个） | A | 蓝灰 tab 图标，正好 5 组常态/选中态，与 5 个 tab 一一对应（早期残留的 `activity-*.png` 已清理） |
| `docs/trd/e-miniprogram.md` | M | 信息架构、operationId 映射、主路径 Mermaid 图、错误文案、5 tab 结构 |
| `docs/diagrams/README.md` | M | 原型截图索引 |
| `docs/diagrams/e-mp-prototype/.gitkeep` | A | 截图目录占位 |
| `docs/trd/e-changelog.md` | A | 本清单 |

## 三、非 E 模块改动（提交时留意）

以下 3 个文件**仅 Markdown 表格对齐，无语义变化**，不属于 E 模块。若只提交 E，请勿 stage：

- `README.md`
- `backend/README.md`
- `docs/13-deployment.md`

## 四、提交建议

只提交 E 模块（精确 add，避免 `git add .`）：

```bash
git add miniprogram/ docs/trd/e-miniprogram.md docs/trd/e-changelog.md docs/diagrams/
git commit -m "feat(e): 微信小程序静态可点原型与契约对齐"
```

建议分支：`feat/e-mp-prototype`（按团队约定短分支合入 main）。

## 五、提交前复核结论（全部通过）

| 维度 | 结果 |
| --- | --- |
| JS 语法 | 全项目 `node --check` 通过 |
| JSON | 全部可解析 |
| 页面完整性 | 11 个注册页面四件套齐全 |
| tabBar | 5 个 tab 图标存在且路径正确 |
| 路由 | 12 条跳转目标全部有效，`navigateTo` 未误指 tabBar 页 |
| 事件绑定 / 组件引用 | 全部闭环，无悬空 |
| 契约禁用词 | `leftNum` / `users/me/enrollments` / `data.items` / `tipText` 扫描 0 命中 |
| 契约脚本 | `python scripts/check_contracts.py` → `OK: openapi.yaml and examples` |
| 错误码映射 | 11 个 code 与契约 enum 一致 |
| 401 并发仿真 | 3 并发 → `reLaunch` 1 次、token 清空，PASS |
| 字段归属 | `changeScore`(CreditLog) 与 `delta`(AdminCreditDeltaRequest) 不冲突 |

**结论：E 模块已达可提交水平，无阻断项。**
