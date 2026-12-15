-- Run after Flyway V1 and V2, only in the isolated local campusbuddy_b_demo schema.
-- The demo runner checks the schema, then sets BCrypt passwords from the local environment.
SET @b_demo_now = DATE_ADD(UTC_TIMESTAMP(), INTERVAL 8 HOUR);

INSERT INTO t_user (campus_id, nickname, user_role, affiliation, account_status, credit_score)
SELECT v.campus_id, v.nickname, v.user_role, 'DEMO', 'NORMAL', 100
FROM (
  SELECT 'BDEMOHOST' AS campus_id, '顾同学 · 发起人' AS nickname, 'USER' AS user_role
  UNION ALL SELECT 'BDEMOADMIN', '本地审核员', 'ADMIN'
  UNION ALL SELECT 'BDEMOLIN', '林同学', 'USER'
  UNION ALL SELECT 'BDEMOZHOU', '周同学', 'USER'
  UNION ALL SELECT 'BDEMOCHEN', '陈同学', 'USER'
) v
WHERE NOT EXISTS (SELECT 1 FROM t_user u WHERE u.campus_id = v.campus_id);

INSERT INTO t_activity
  (publisher_id,title,type,description,campus,place,place_note,start_time,end_time,enroll_deadline,
   min_num,max_num,enroll_num,need_confirm,status,submitted_time,create_time,update_time)
SELECT host.id,v.title,v.type,'成员 B 的本地合成数据','BAOSHAN',v.place,'仅用于课程演示',
  TIMESTAMPADD(HOUR,v.hours_from_now,@b_demo_now),
  TIMESTAMPADD(HOUR,v.hours_from_now + 2,@b_demo_now),
  TIMESTAMPADD(HOUR,v.hours_from_now - 1,@b_demo_now),
  v.minimum,v.maximum,v.enrolled,FALSE,v.status,
  TIMESTAMPADD(HOUR,-72,@b_demo_now),TIMESTAMPADD(HOUR,-72,@b_demo_now),@b_demo_now
FROM (
  SELECT '演示样本 · 周末自习' AS title, 'STUDY' AS type, '图书馆' AS place, 12 AS hours_from_now,
    3 AS minimum, 8 AS maximum, 1 AS enrolled, 'SIGNUP' AS status
  UNION ALL SELECT '演示样本 · 操场慢跑', 'SPORT', '田径场', 24, 2, 3, 2, 'GROUPED'
  UNION ALL SELECT '演示样本 · 食堂拼桌', 'MEAL', '一食堂', 48, 2, 2, 2, 'GROUPED'
  UNION ALL SELECT '演示样本 · 校园散步', 'TRIP', '西门', -24, 2, 5, 2, 'FINISHED'
) v
JOIN t_user host ON host.campus_id='BDEMOHOST' AND host.affiliation='DEMO'
WHERE NOT EXISTS (SELECT 1 FROM t_activity a WHERE a.publisher_id=host.id AND a.title=v.title);

INSERT INTO t_activity_tag (activity_id,tag_id,sort_no)
SELECT a.id,t.id,0 FROM t_activity a
JOIN t_user host ON host.id=a.publisher_id AND host.campus_id='BDEMOHOST' AND host.affiliation='DEMO'
JOIN t_tag t ON t.id=CASE a.type WHEN 'MEAL' THEN 1 WHEN 'SPORT' THEN 2 WHEN 'STUDY' THEN 3 WHEN 'TRIP' THEN 4 END
WHERE a.title LIKE '演示样本 · %'
  AND NOT EXISTS (SELECT 1 FROM t_activity_tag atag WHERE atag.activity_id=a.id AND atag.tag_id=t.id);

INSERT INTO t_signup (activity_id,user_id,status,apply_msg,signup_time,signed_time,update_time)
SELECT a.id,u.id,v.status,'成员 B 演示报名',
  TIMESTAMPADD(MINUTE,v.position,a.create_time),
  CASE WHEN v.status='DONE' THEN a.start_time ELSE NULL END,a.update_time
FROM (
  SELECT '演示样本 · 周末自习' AS title, 'BDEMOHOST' AS campus_id, 'APPROVED' AS status, 0 AS position
  UNION ALL SELECT '演示样本 · 操场慢跑', 'BDEMOHOST', 'APPROVED', 0
  UNION ALL SELECT '演示样本 · 操场慢跑', 'BDEMOLIN', 'APPROVED', 1
  UNION ALL SELECT '演示样本 · 食堂拼桌', 'BDEMOHOST', 'APPROVED', 0
  UNION ALL SELECT '演示样本 · 食堂拼桌', 'BDEMOZHOU', 'APPROVED', 1
  UNION ALL SELECT '演示样本 · 食堂拼桌', 'BDEMOCHEN', 'WAITLIST', 2
  UNION ALL SELECT '演示样本 · 校园散步', 'BDEMOHOST', 'DONE', 0
  UNION ALL SELECT '演示样本 · 校园散步', 'BDEMOLIN', 'UNSETTLED', 1
) v
JOIN t_user host ON host.campus_id='BDEMOHOST' AND host.affiliation='DEMO'
JOIN t_activity a ON a.publisher_id=host.id AND a.title=v.title
JOIN t_user u ON u.campus_id=v.campus_id AND u.affiliation='DEMO'
WHERE NOT EXISTS (SELECT 1 FROM t_signup s WHERE s.activity_id=a.id AND s.user_id=u.id);

INSERT INTO t_activity_transition (activity_id,signup_id,actor_id,from_status,to_status,reason,create_time)
SELECT a.id,NULL,NULL,NULL,a.status,'DEMO_SEED',a.create_time
FROM t_activity a JOIN t_user u ON u.id=a.publisher_id AND u.campus_id='BDEMOHOST' AND u.affiliation='DEMO'
WHERE a.title LIKE '演示样本 · %'
  AND NOT EXISTS (SELECT 1 FROM t_activity_transition l WHERE l.activity_id=a.id AND l.reason='DEMO_SEED');
