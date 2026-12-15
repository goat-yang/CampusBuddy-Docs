-- B depends on the user and tag tables in V1__a_user.sql.
CREATE TABLE t_activity_category (
  type VARCHAR(16) PRIMARY KEY,
  display_name VARCHAR(40) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  sort_no INT NOT NULL,
  CHECK (sort_no >= 0)
);

INSERT INTO t_activity_category (type, display_name, enabled, sort_no) VALUES
  ('MEAL', '拼饭', TRUE, 10),
  ('SPORT', '运动', TRUE, 20),
  ('STUDY', '学习', TRUE, 30),
  ('TRIP', '出游', TRUE, 40),
  ('CONTEST', '竞赛', TRUE, 50),
  ('FUN', '娱乐', TRUE, 60),
  ('OTHER', '其他', TRUE, 70);

CREATE TABLE t_activity (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  publisher_id BIGINT NOT NULL,
  title VARCHAR(40) NOT NULL,
  type VARCHAR(16) NOT NULL,
  description VARCHAR(2000) NOT NULL,
  campus VARCHAR(16) NOT NULL,
  place VARCHAR(40) NOT NULL,
  place_note VARCHAR(80),
  start_time DATETIME(0) NOT NULL,
  end_time DATETIME(0) NOT NULL,
  enroll_deadline DATETIME(0) NOT NULL,
  min_num INT NOT NULL,
  max_num INT NOT NULL,
  enroll_num INT NOT NULL DEFAULT 0,
  need_confirm BOOLEAN NOT NULL DEFAULT FALSE,
  status VARCHAR(16) NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  submitted_time DATETIME(0),
  sign_token_hash CHAR(64),
  sign_token_expires_at DATETIME(0),
  create_time DATETIME(0) NOT NULL,
  update_time DATETIME(0) NOT NULL,
  CONSTRAINT fk_activity_publisher FOREIGN KEY (publisher_id) REFERENCES t_user(id),
  CONSTRAINT fk_activity_category FOREIGN KEY (type) REFERENCES t_activity_category(type),
  CONSTRAINT ck_activity_time CHECK (enroll_deadline <= start_time AND start_time < end_time),
  CONSTRAINT ck_activity_capacity CHECK (
    min_num >= 2 AND min_num <= max_num AND max_num <= 20
    AND enroll_num >= 0 AND enroll_num <= max_num
  )
);
CREATE INDEX ix_activity_public_start ON t_activity (deleted, status, start_time, id);
CREATE INDEX ix_activity_public_type ON t_activity (deleted, type, campus, start_time, id);
CREATE INDEX ix_activity_publisher ON t_activity (publisher_id, deleted, create_time, id);
CREATE INDEX ix_activity_submitted ON t_activity (publisher_id, submitted_time);
CREATE INDEX ix_activity_deadline ON t_activity (status, enroll_deadline, id);
CREATE INDEX ix_activity_end ON t_activity (status, end_time, id);

CREATE TABLE t_activity_tag (
  activity_id BIGINT NOT NULL,
  tag_id BIGINT NOT NULL,
  sort_no INT NOT NULL,
  PRIMARY KEY (activity_id, tag_id),
  CONSTRAINT fk_activity_tag_activity FOREIGN KEY (activity_id) REFERENCES t_activity(id),
  CONSTRAINT fk_activity_tag_tag FOREIGN KEY (tag_id) REFERENCES t_tag(id)
);
CREATE INDEX ix_activity_tag_tag ON t_activity_tag (tag_id, activity_id);

CREATE TABLE t_activity_image (
  activity_id BIGINT NOT NULL,
  sort_no INT NOT NULL,
  url VARCHAR(512) NOT NULL,
  PRIMARY KEY (activity_id, sort_no),
  CONSTRAINT fk_activity_image_activity FOREIGN KEY (activity_id) REFERENCES t_activity(id)
);

CREATE TABLE t_signup (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL,
  apply_msg VARCHAR(200),
  signup_time DATETIME(0) NOT NULL,
  signed_time DATETIME(0),
  update_time DATETIME(0) NOT NULL,
  CONSTRAINT uk_signup_activity_user UNIQUE (activity_id, user_id),
  CONSTRAINT fk_signup_activity FOREIGN KEY (activity_id) REFERENCES t_activity(id),
  CONSTRAINT fk_signup_user FOREIGN KEY (user_id) REFERENCES t_user(id)
);
CREATE INDEX ix_signup_queue ON t_signup (activity_id, status, signup_time, id);
CREATE INDEX ix_signup_user_status ON t_signup (user_id, status, activity_id);

CREATE TABLE t_favorite (
  user_id BIGINT NOT NULL,
  activity_id BIGINT NOT NULL,
  create_time DATETIME(0) NOT NULL,
  PRIMARY KEY (user_id, activity_id),
  CONSTRAINT fk_favorite_user FOREIGN KEY (user_id) REFERENCES t_user(id),
  CONSTRAINT fk_favorite_activity FOREIGN KEY (activity_id) REFERENCES t_activity(id)
);

CREATE TABLE t_activity_transition (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  signup_id BIGINT,
  actor_id BIGINT,
  from_status VARCHAR(16),
  to_status VARCHAR(16) NOT NULL,
  reason VARCHAR(200) NOT NULL,
  create_time DATETIME(0) NOT NULL,
  CONSTRAINT fk_activity_transition_activity FOREIGN KEY (activity_id) REFERENCES t_activity(id),
  CONSTRAINT fk_activity_transition_signup FOREIGN KEY (signup_id) REFERENCES t_signup(id)
);
CREATE INDEX ix_activity_transition_history ON t_activity_transition (activity_id, id);

CREATE TABLE t_activity_series (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  publisher_id BIGINT NOT NULL,
  anchor_activity_id BIGINT NOT NULL UNIQUE,
  interval_days INT NOT NULL,
  occurrence_count INT NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  create_time DATETIME(0) NOT NULL,
  update_time DATETIME(0) NOT NULL,
  CHECK (interval_days BETWEEN 1 AND 365 AND occurrence_count BETWEEN 2 AND 12),
  CONSTRAINT fk_activity_series_publisher FOREIGN KEY (publisher_id) REFERENCES t_user(id),
  CONSTRAINT fk_activity_series_anchor FOREIGN KEY (anchor_activity_id) REFERENCES t_activity(id)
);
CREATE INDEX ix_activity_series_publisher ON t_activity_series (publisher_id, id);

CREATE TABLE t_activity_series_instance (
  series_id BIGINT NOT NULL,
  occurrence_no INT NOT NULL,
  activity_id BIGINT NOT NULL UNIQUE,
  PRIMARY KEY (series_id, occurrence_no),
  CONSTRAINT fk_activity_series_instance_series FOREIGN KEY (series_id) REFERENCES t_activity_series(id),
  CONSTRAINT fk_activity_series_instance_activity FOREIGN KEY (activity_id) REFERENCES t_activity(id)
);
