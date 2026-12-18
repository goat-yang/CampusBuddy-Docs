ALTER TABLE t_user ADD COLUMN delete_request_time TIMESTAMP NULL;

CREATE TABLE t_browse_log (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  activity_id BIGINT NOT NULL,
  view_time TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX uk_browse_user_activity ON t_browse_log (user_id, activity_id);
CREATE INDEX idx_browse_user_time ON t_browse_log (user_id, view_time);
