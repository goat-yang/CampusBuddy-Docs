-- Owner C. Recommendation config, exposure events and targeted invites.
-- No table here holds seats or enrollment state: module B stays the only writer of those.

CREATE TABLE t_reco_config (
  id BIGINT NOT NULL PRIMARY KEY,
  w_tag DECIMAL(4, 2) NOT NULL,
  w_time DECIMAL(4, 2) NOT NULL,
  w_geo DECIMAL(4, 2) NOT NULL,
  w_credit DECIMAL(4, 2) NOT NULL,
  w_hot DECIMAL(4, 2) NOT NULL,
  w_cf DECIMAL(4, 2) NOT NULL,
  recall_size INT NOT NULL,
  cache_ttl_sec INT NOT NULL,
  operator_id BIGINT NULL,
  update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Single row. Weights are the ones documented in docs/12-recommendation.md and sum to 1.00.
INSERT INTO t_reco_config (id, w_tag, w_time, w_geo, w_credit, w_hot, w_cf, recall_size, cache_ttl_sec)
VALUES (1, 0.28, 0.18, 0.15, 0.13, 0.12, 0.14, 300, 600);

CREATE TABLE t_reco_event (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  batch_id VARCHAR(36) NOT NULL,
  activity_id BIGINT NOT NULL,
  event_type VARCHAR(16) NOT NULL,
  position INT NOT NULL,
  scene VARCHAR(16) NOT NULL,
  score DECIMAL(6, 4) NULL,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_reco_event_user ON t_reco_event (user_id, event_type);
CREATE INDEX idx_reco_event_activity ON t_reco_event (activity_id, event_type);
CREATE INDEX idx_reco_event_batch ON t_reco_event (batch_id);

-- One row per (activity, invited user). Keeps the "同一候选人 7 日内不重复" rule
-- enforceable without scanning the event log.
CREATE TABLE t_reco_invite (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  from_user_id BIGINT NOT NULL,
  to_user_id BIGINT NOT NULL,
  create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_reco_invite_target ON t_reco_invite (activity_id, to_user_id);
CREATE INDEX idx_reco_invite_from ON t_reco_invite (from_user_id, create_time);
