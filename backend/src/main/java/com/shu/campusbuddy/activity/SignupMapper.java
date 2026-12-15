package com.shu.campusbuddy.activity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import static com.shu.campusbuddy.activity.ActivityModel.*;

@Repository
class SignupMapper {
  private final JdbcClient db;

  SignupMapper(JdbcClient db) {
    this.db = db;
  }

  Optional<Signup> forUser(long activity, long user) {
    return db.sql("SELECT * FROM t_signup WHERE activity_id=:activity AND user_id=:user")
        .param("activity", activity).param("user", user).query(SignupMapper::row).optional();
  }

  Optional<Signup> byId(long id) {
    return db.sql("SELECT * FROM t_signup WHERE id=:id").param("id", id).query(SignupMapper::row).optional();
  }

  Signup create(long activity, long user, SignupStatus status, String message, LocalDateTime now) {
    var key = new GeneratedKeyHolder();
    db.sql("""
        INSERT INTO t_signup (activity_id,user_id,status,apply_msg,signup_time,update_time)
        VALUES (:activity,:user,:status,:message,:now,:now)
        """).param("activity", activity).param("user", user).param("status", status.name())
        .param("message", message).param("now", now).update(key, "id");
    return new Signup(key.getKey().longValue(), activity, user, status, message, now, null);
  }

  Signup reopen(Signup signup, SignupStatus status, String message, LocalDateTime now) {
    db.sql("""
        UPDATE t_signup SET status=:status,apply_msg=:message,signup_time=:now,signed_time=NULL,update_time=:now
        WHERE id=:id
        """).param("status", status.name()).param("message", message).param("now", now).param("id", signup.id()).update();
    return new Signup(signup.id(), signup.activityId(), signup.userId(), status, message, now, null);
  }

  Signup status(Signup signup, SignupStatus status, LocalDateTime now) {
    db.sql("UPDATE t_signup SET status=:status,update_time=:now WHERE id=:id")
        .param("status", status.name()).param("now", now).param("id", signup.id()).update();
    return new Signup(signup.id(), signup.activityId(), signup.userId(), status, signup.applyMsg(),
        signup.signupTime(), signup.signedTime());
  }

  void signed(long signup, LocalDateTime now) {
    db.sql("UPDATE t_signup SET signed_time=:now,update_time=:now WHERE id=:id AND signed_time IS NULL")
        .param("now", now).param("id", signup).update();
  }

  Optional<Clash> conflict(long user, Activity activity) {
    // READ COMMITTED observes the latest committed holds after we serialize on t_user.
    return db.sql("""
        SELECT a.title,a.start_time FROM t_signup s JOIN t_activity a ON a.id=s.activity_id
        WHERE s.user_id=:user AND s.activity_id<>:activity AND s.status='APPROVED'
          AND a.deleted=FALSE AND a.status IN ('SIGNUP','GROUPED','ONGOING')
          AND a.start_time>:from AND a.start_time<:to
        ORDER BY a.start_time,a.id LIMIT 1
        """).param("user", user).param("activity", activity.id())
        .param("from", activity.start().minusMinutes(60)).param("to", activity.start().plusMinutes(60))
        .query((rs, row) -> new Clash(rs.getString("title"), ActivityMapper.date(rs, "start_time"))).optional();
  }

  List<Signup> inStates(long activity, List<SignupStatus> states) {
    return db.sql("""
        SELECT * FROM t_signup WHERE activity_id=:activity AND status IN (:states) ORDER BY signup_time,id
        """).param("activity", activity).param("states", states.stream().map(Enum::name).toList())
        .query(SignupMapper::row).list();
  }

  List<Signup> page(long activity, Page page) {
    return db.sql("""
        SELECT * FROM t_signup WHERE activity_id=:activity ORDER BY signup_time,id LIMIT :size OFFSET :offset
        """).param("activity", activity).param("size", page.size()).param("offset", page.offset())
        .query(SignupMapper::row).list();
  }

  List<Signup> all(long activity) {
    return db.sql("SELECT * FROM t_signup WHERE activity_id=:activity ORDER BY signup_time,id")
        .param("activity", activity).query(SignupMapper::row).list();
  }

  long count(long activity) {
    return db.sql("SELECT COUNT(*) FROM t_signup WHERE activity_id=:activity").param("activity", activity)
        .query(Long.class).single();
  }

  int waiting(long activity) {
    return db.sql("SELECT COUNT(*) FROM t_signup WHERE activity_id=:activity AND status='WAITLIST'")
        .param("activity", activity).query(Integer.class).single();
  }

  private static Signup row(ResultSet rs, int row) throws SQLException {
    return new Signup(rs.getLong("id"), rs.getLong("activity_id"), rs.getLong("user_id"),
        SignupStatus.valueOf(rs.getString("status")), rs.getString("apply_msg"),
        ActivityMapper.date(rs, "signup_time"), ActivityMapper.date(rs, "signed_time"));
  }

  record Clash(String title, LocalDateTime start) {}
}
