# 成员 B｜活动与报名数据库设计

迁移文件为 `backend/src/main/resources/db/migration/V2__b_activity.sql`。依赖 A 的 `V1__a_user.sql` 与 `t_user`、`t_tag`。实体 ID 为 `BIGINT`。活动、报名和审计的业务时间使用北京时间 `DATETIME(0)`，Java 以 `LocalDateTime` 绑定。使用 MySQL 8/InnoDB，数据库字符集设为 `utf8mb4`。SQL 初始化七个契约分类。

## 表与字段

| 表 | 字段和类型 | 键与索引 |
| --- | --- | --- |
| `t_activity_category` | `type VARCHAR(16)` 契约分类，`display_name VARCHAR(40)` 展示名称，`enabled BOOLEAN` 启停，`sort_no INT` 排序 | `type` 主键。分类管理维护现有枚举的展示和启用状态。 |
| `t_activity` | `id,publisher_id BIGINT`；`title VARCHAR(40)`、`type,campus,status VARCHAR(16)`、`description VARCHAR(2000)`、`place VARCHAR(40)`、`place_note VARCHAR(80)`；`start_time,end_time,enroll_deadline DATETIME(0)`；`min_num,max_num,enroll_num INT`；`need_confirm,deleted BOOLEAN`；`submitted_time,create_time,update_time DATETIME(0)`；`sign_token_hash CHAR(64)` 和 `sign_token_expires_at DATETIME(0)` | `id` 主键，外键关联发起人与分类。索引覆盖公开列表、类型和校区筛选、发起人查询、每日提交计数、截止与结束扫描。DB 检查人数区间和时间顺序。 |
| `t_activity_tag` | `activity_id,tag_id BIGINT`，`sort_no INT` 标签顺序 | 复合主键 `(activity_id,tag_id)`，两列分别关联活动和标签。反向索引 `(tag_id,activity_id)`。 |
| `t_activity_image` | `activity_id BIGINT`、`sort_no INT`、`url VARCHAR(512)` | `(activity_id,sort_no)` 主键。首张是封面。只保存 URL。 |
| `t_signup` | `id,activity_id,user_id BIGINT`、`status VARCHAR(16)`、`apply_msg VARCHAR(200)`、`signup_time,signed_time,update_time DATETIME(0)` | `id` 主键，活动与用户外键，`(activity_id,user_id)` 唯一。`(activity_id,status,signup_time,id)` 支持 FIFO，`(user_id,status,activity_id)` 支持冲突与个人查询。 |
| `t_favorite` | `user_id,activity_id BIGINT`、`create_time DATETIME(0)` | `(user_id,activity_id)` 主键，两列分别关联用户与活动。 |
| `t_activity_transition` | `id,activity_id,signup_id,actor_id BIGINT`，`from_status,to_status VARCHAR(16)`，`reason VARCHAR(200)`，`create_time DATETIME(0)` | `id` 主键，活动和可空报名外键，`(activity_id,id)` 按顺序追溯。系统动作的 `actor_id` 为空。 |
| `t_activity_series` | `id,publisher_id,anchor_activity_id BIGINT`，`interval_days,occurrence_count INT`，`active BOOLEAN`，`create_time,update_time DATETIME(0)` | `id` 主键，模板活动唯一并关联活动表，发起人关联用户。`(publisher_id,id)` 索引。 |
| `t_activity_series_instance` | `series_id,activity_id BIGINT`，`occurrence_no INT` | `(series_id,occurrence_no)` 主键，实例活动 `activity_id` 唯一，两个外键。 |

B 复用 A 的 `t_idempotency`。请求按用户、HTTP 方法及资源路径、UUID 归一后锁定。重复成功请求回放第一次的完整封套，同键异体返回 `40905`。失败会回滚占用记录，允许恢复后重试，失败封套回放待 A、B 对齐。图片字节保存在配置目录。

## 状态和事务

- 提交事务保存活动、标签、图片和迁移记录。审核通过时创建发起人的正式报名，初始总人数为 1。这是 B 当前采用的业务口径。
- 报名、审批、取消、递补、下架和扫描均锁定活动行。正式占位前锁定用户行，在 `READ COMMITTED` 查询该用户的其他正式报名。递补事务按用户 ID 锁定候选人，再按 `signup_time,id` 复核 FIFO 资格。
- 名额先在 Redis Lua 中以 DB 余量初始化，再原子 `DECR`。随后条件更新 `enroll_num`、写报名和迁移记录。Redis 座位键默认 60 秒过期，展示余量直接读 DB。DB 回滚或 Redis 响应丢失后，下一次持锁操作使用 DB 余量重新初始化。条件更新和 DB 检查约束保护人数，报名唯一索引保护重复提交。
- 取消正式报名归还一个名额。截止前按 FIFO 递补，复核封禁和冲突。需确认的活动把递补者转为 `APPLYING`，由发起人审批。主动取消后重报复用原记录，更新申请时间和候补顺序。已拒绝记录保留。
- 到截止仍未成团时下架。成团后按开始和结束时间流转。正式报名结束时进入 `UNSETTLED`，发起人逐人确认后变为 `DONE` 或 `NOSHOW`。签到单独记录真实签到时间。定时任务重复执行前先锁定并重新检查状态。
- 删除只标记 `deleted` 并记录审计。周期服务按北京时间物化多个独立草稿，各期单独审核。关闭周期软删除尚处于草稿的实例，保留其他实例及历史。

```mermaid
erDiagram
  t_user ||--o{ t_activity : publishes
  t_activity_category ||--o{ t_activity : categorizes
  t_activity ||--o{ t_signup : accepts
  t_user ||--o{ t_signup : enrolls
  t_activity ||--o{ t_activity_tag : binds
  t_tag ||--o{ t_activity_tag : labels
  t_activity ||--o{ t_activity_image : shows
  t_activity ||--o{ t_favorite : receives
  t_user ||--o{ t_favorite : marks
  t_activity ||--o{ t_activity_transition : records
  t_activity_series ||--|{ t_activity_series_instance : materializes
  t_activity ||--o| t_activity_series_instance : instantiates
```
