ALTER TABLE t_report ADD COLUMN claim_admin_id BIGINT NULL;
ALTER TABLE t_report ADD COLUMN claim_time TIMESTAMP NULL;

ALTER TABLE t_activity ADD COLUMN pin_requested BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE t_ops_setting (
  setting_key VARCHAR(64) NOT NULL PRIMARY KEY,
  value_int INT NOT NULL,
  update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE t_credit_appeal (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  record_id BIGINT NOT NULL,
  reason VARCHAR(200) NOT NULL,
  appeal_status VARCHAR(16) NOT NULL,
  result VARCHAR(200) NULL,
  handler_id BIGINT NULL,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_appeal_record ON t_credit_appeal (record_id);
CREATE INDEX idx_appeal_status ON t_credit_appeal (appeal_status, create_time);
