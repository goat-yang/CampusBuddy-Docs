-- Owner D. Credit ledger, station messages, reviews, reports, sensitive words,
-- admin operation log and subscribe log.
--
-- Credit is append-only (RL-05): t_credit_record only ever receives INSERTs.
-- t_user.credit_score is a cache written by the same transaction that inserts the
-- ledger row, so the cached number can always be re-derived from the ledger.
-- Recommended tables of module C (t_reco_event, V3) are not created here.

CREATE TABLE t_credit_record (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  change_score INT NOT NULL,
  before_score INT NOT NULL,
  after_score INT NOT NULL,
  reason VARCHAR(200) NOT NULL,
  biz_type VARCHAR(32) NOT NULL,
  operator_id BIGINT NULL,
  ref_type VARCHAR(16) NULL,
  ref_id BIGINT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_credit_user_time ON t_credit_record (user_id, create_time);
CREATE INDEX idx_credit_ref ON t_credit_record (ref_type, ref_id);

CREATE TABLE t_message (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  msg_type VARCHAR(32) NOT NULL,
  title VARCHAR(100) NOT NULL,
  content VARCHAR(500) NOT NULL,
  biz_id BIGINT NULL,
  read_flag BOOLEAN NOT NULL DEFAULT FALSE,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_message_user_read ON t_message (user_id, read_flag);

-- One review per reviewer, activity and target. MySQL has no partial unique index,
-- so the pair with a NULL target is checked inside ReviewService and only the
-- non-null columns get indexes. (activity_id, from_user_id, to_user_id) cannot be a
-- unique key while to_user_id is nullable: two NULLs would not collide anyway.
CREATE TABLE t_review (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  from_user_id BIGINT NOT NULL,
  to_user_id BIGINT NULL,
  score INT NOT NULL,
  content VARCHAR(500) NOT NULL,
  tag_names VARCHAR(200) NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_review_activity ON t_review (activity_id);
CREATE INDEX idx_review_to_user ON t_review (to_user_id);

CREATE TABLE t_report (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  reporter_id BIGINT NOT NULL,
  target_type VARCHAR(16) NOT NULL,
  target_id BIGINT NOT NULL,
  reason_type VARCHAR(16) NOT NULL,
  content VARCHAR(500) NOT NULL,
  evidence_urls VARCHAR(1000) NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  result VARCHAR(500) NULL,
  handler_id BIGINT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_report_reporter ON t_report (reporter_id, create_time);
CREATE INDEX idx_report_status ON t_report (status, create_time);

CREATE TABLE t_sensitive_word (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  word VARCHAR(64) NOT NULL,
  category VARCHAR(32) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_sensitive_word ON t_sensitive_word (word);

CREATE TABLE t_admin_op_log (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  admin_id BIGINT NOT NULL,
  module VARCHAR(32) NOT NULL,
  action VARCHAR(32) NOT NULL,
  target VARCHAR(64) NOT NULL,
  before_json VARCHAR(2000) NULL,
  after_json VARCHAR(2000) NULL,
  ip VARCHAR(64) NULL,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_admin_log_time ON t_admin_op_log (create_time);

CREATE TABLE t_subscribe_log (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  template_ids VARCHAR(512) NOT NULL,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_subscribe_user ON t_subscribe_log (user_id, create_time);

-- Demo word list for the course demo only. Mild, obviously sample data; real wording
-- would be maintained by the operations team, not by a migration.
INSERT INTO t_sensitive_word (word, category) VALUES
  ('代考', 'EXAM'),
  ('替考', 'EXAM'),
  ('出售答案', 'EXAM'),
  ('包过', 'EXAM'),
  ('刷单', 'FRAUD'),
  ('刷好评', 'FRAUD'),
  ('加微信返现', 'AD'),
  ('扫码领红包', 'AD'),
  ('博彩', 'GAMBLING'),
  ('贷款秒批', 'FRAUD'),
  ('办证', 'ILLEGAL'),
  ('低价代购', 'AD');
