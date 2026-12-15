-- Run against the intended local MySQL instance with an authorized account.
-- The name must be unused. The absence of IF NOT EXISTS prevents silent reuse.
CREATE DATABASE campusbuddy_b_test
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- Supply an existing test account with privileges limited to this schema.
-- Flyway applies V1__a_user.sql and V2__b_activity.sql after the app connects.
