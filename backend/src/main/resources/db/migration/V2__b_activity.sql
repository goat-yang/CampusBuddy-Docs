-- Owner B. Activity, signup, favorite, upload. Credit-era tables belong to D (V4+).
-- Seat invariant: an activity never has more occupying signups than max_num.
-- Occupying statuses are APPROVED, DONE, NOSHOW and UNSETTLED. APPLYING, WAITLIST,
-- REJECTED and CANCELED do not hold a seat.

CREATE TABLE t_activity (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  publisher_id BIGINT NOT NULL,
  title VARCHAR(40) NOT NULL,
  activity_type VARCHAR(16) NOT NULL,
  campus VARCHAR(16) NOT NULL,
  place VARCHAR(40) NOT NULL,
  place_note VARCHAR(80) NULL,
  description VARCHAR(2000) NOT NULL,
  cover VARCHAR(512) NULL,
  start_time TIMESTAMP NOT NULL,
  end_time TIMESTAMP NOT NULL,
  enroll_deadline TIMESTAMP NOT NULL,
  min_num INT NOT NULL,
  max_num INT NOT NULL,
  need_confirm BOOLEAN NOT NULL DEFAULT FALSE,
  allow_waitlist BOOLEAN NOT NULL DEFAULT TRUE,
  activity_status VARCHAR(16) NOT NULL,
  sign_code VARCHAR(6) NULL,
  offline_reason VARCHAR(200) NULL,
  reject_reason VARCHAR(200) NULL,
  audit_admin_id BIGINT NULL,
  audit_time TIMESTAMP NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_activity_status_start ON t_activity (activity_status, start_time);
CREATE INDEX idx_activity_publisher ON t_activity (publisher_id, activity_status);
CREATE INDEX idx_activity_campus ON t_activity (campus, activity_status);

CREATE TABLE t_activity_tag (
  activity_id BIGINT NOT NULL,
  tag_id BIGINT NOT NULL,
  sort_no INT NOT NULL,
  PRIMARY KEY (activity_id, tag_id)
);

CREATE INDEX idx_activity_tag_tag ON t_activity_tag (tag_id);

CREATE TABLE t_activity_image (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  url VARCHAR(512) NOT NULL,
  sort_no INT NOT NULL
);

CREATE INDEX idx_activity_image_activity ON t_activity_image (activity_id);

CREATE TABLE t_signup (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  signup_status VARCHAR(16) NOT NULL,
  apply_msg VARCHAR(200) NULL,
  signup_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  settle_time TIMESTAMP NULL,
  signed BOOLEAN NOT NULL DEFAULT FALSE,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- One row per user and activity. Re-enrolling after a cancel reuses the row
-- instead of inserting a second one, so a replay never creates duplicate rows.
CREATE UNIQUE INDEX uk_signup_activity_user ON t_signup (activity_id, user_id);
CREATE INDEX idx_signup_user_status ON t_signup (user_id, signup_status);
CREATE INDEX idx_signup_activity_status ON t_signup (activity_id, signup_status);

CREATE TABLE t_favorite (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  activity_id BIGINT NOT NULL,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_favorite_user_activity ON t_favorite (user_id, activity_id);

CREATE TABLE t_upload (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  idem_key VARCHAR(36) NOT NULL,
  url VARCHAR(512) NOT NULL,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_upload_user_idem ON t_upload (user_id, idem_key);
