package com.shu.campusbuddy.activity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import static com.shu.campusbuddy.activity.ActivityModel.*;

@Repository
class ActivityMapper {
  private static final String PUBLIC = """
      a.deleted = FALSE AND (a.status = 'SIGNUP' OR
        (a.status = 'GROUPED' AND a.enroll_num < a.max_num)) AND a.enroll_deadline > :now
      """;
  private static final String WRITE_FIELDS = """
      title=:title, type=:type, description=:description, campus=:campus, place=:place,
      place_note=:placeNote, start_time=:start, end_time=:end, enroll_deadline=:deadline,
      min_num=:min, max_num=:max, need_confirm=:confirm, status=:status, submitted_time=:submitted,
      update_time=:now
      """;
  private final JdbcClient db;

  ActivityMapper(JdbcClient db) {
    this.db = db;
  }

  Optional<Activity> activity(long id, boolean lock) {
    return db.sql("SELECT * FROM t_activity WHERE id=:id AND deleted=FALSE" + (lock ? " FOR UPDATE" : ""))
        .param("id", id).query(ActivityMapper::activityRow).optional();
  }

  long create(long publisher, ActivityRequests.Write request, ActivityValidator.Times times, LocalDateTime now) {
    var key = new GeneratedKeyHolder();
    db.sql("""
        INSERT INTO t_activity (publisher_id, title, type, description, campus, place, place_note,
          start_time, end_time, enroll_deadline, min_num, max_num, need_confirm, status,
          submitted_time, create_time, update_time)
        VALUES (:publisher, :title, :type, :description, :campus, :place, :placeNote,
          :start, :end, :deadline, :min, :max, :confirm, :status, :submitted, :now, :now)
        """).paramSource(writeParams(request, times, now, request.status() == Status.PENDING ? now : null)
            .addValue("publisher", publisher)).update(key, "id");
    return key.getKey().longValue();
  }

  void update(long id, ActivityRequests.Write request, ActivityValidator.Times times, LocalDateTime now,
              LocalDateTime submitted) {
    db.sql("UPDATE t_activity SET " + WRITE_FIELDS + " WHERE id=:id")
        .paramSource(writeParams(request, times, now, submitted).addValue("id", id)).update();
  }

  LocalDateTime submitted(long id) {
    return db.sql("SELECT submitted_time FROM t_activity WHERE id=:id").param("id", id)
        .query((rs, row) -> date(rs, "submitted_time")).optional().orElse(null);
  }

  void updateDescription(long id, String description, String placeNote, LocalDateTime now) {
    db.sql("UPDATE t_activity SET description=:description, place_note=:note, update_time=:now WHERE id=:id")
        .param("description", description).param("note", placeNote).param("now", now).param("id", id).update();
  }

  long dailySubmissions(long user, LocalDateTime now, long exclude) {
    return db.sql("""
        SELECT COUNT(*) FROM t_activity WHERE publisher_id=:user AND submitted_time>=:start
          AND submitted_time<:end AND id<>:exclude
        """).param("user", user).param("start", now.toLocalDate().atStartOfDay())
        .param("end", now.toLocalDate().plusDays(1).atStartOfDay()).param("exclude", exclude)
        .query(Long.class).single();
  }

  void replaceMediaAndTags(long id, List<Integer> tags, List<String> images) {
    if (db.sql("SELECT COUNT(*) FROM t_tag WHERE deleted=FALSE AND id IN (:ids)")
        .param("ids", tags).query(Integer.class).single() != tags.size()) {
      throw com.shu.campusbuddy.common.ApiException.bad("tagIds", "标签不存在或已停用");
    }
    db.sql("DELETE FROM t_activity_tag WHERE activity_id=:id").param("id", id).update();
    db.sql("DELETE FROM t_activity_image WHERE activity_id=:id").param("id", id).update();
    for (int index = 0; index < tags.size(); index++) {
      db.sql("INSERT INTO t_activity_tag (activity_id,tag_id,sort_no) VALUES (:id,:tag,:sort)")
          .param("id", id).param("tag", tags.get(index)).param("sort", index).update();
    }
    for (int index = 0; index < images.size(); index++) {
      db.sql("INSERT INTO t_activity_image (activity_id,url,sort_no) VALUES (:id,:url,:sort)")
          .param("id", id).param("url", images.get(index)).param("sort", index).update();
    }
  }

  List<Integer> tagIds(long id) {
    return db.sql("SELECT tag_id FROM t_activity_tag WHERE activity_id=:id ORDER BY sort_no")
        .param("id", id).query(Integer.class).list();
  }

  List<String> tags(long id) {
    return db.sql("""
        SELECT t.name FROM t_activity_tag a JOIN t_tag t ON t.id=a.tag_id
        WHERE a.activity_id=:id ORDER BY a.sort_no
        """).param("id", id).query(String.class).list();
  }

  List<String> images(long id) {
    return db.sql("SELECT url FROM t_activity_image WHERE activity_id=:id ORDER BY sort_no")
        .param("id", id).query(String.class).list();
  }

  Optional<Account> account(long id, boolean lock) {
    return db.sql("SELECT * FROM t_user WHERE id=:id AND deleted=FALSE" + (lock ? " FOR UPDATE" : ""))
        .param("id", id).query((rs, row) -> new Account(rs.getLong("id"), rs.getString("nickname"),
            rs.getString("avatar"), rs.getString("college"), rs.getInt("credit_score"),
            rs.getString("account_status"), rs.getString("campus") == null ? null : Campus.valueOf(rs.getString("campus")),
            rs.getString("campus_id") != null)).optional();
  }

  void lockAccounts(List<Long> ids) {
    if (!ids.isEmpty()) {
      db.sql("SELECT id FROM t_user WHERE id IN (:ids) ORDER BY id FOR UPDATE")
          .param("ids", ids).query(Long.class).list();
    }
  }

  Rows publicList(Filter filter, Campus home, Page page, LocalDateTime now, List<Long> ranked) {
    var params = new MapSqlParameterSource("now", now);
    StringBuilder where = new StringBuilder(PUBLIC);
    clause(where, params, " AND a.type=:type", "type", filter.type() == null ? null : filter.type().name());
    clause(where, params, " AND a.campus=:campus", "campus", filter.campus() == null ? null : filter.campus().name());
    clause(where, params, """
         AND EXISTS (SELECT 1 FROM t_activity_tag atag JOIN t_tag tag ON tag.id=atag.tag_id
           WHERE atag.activity_id=a.id AND tag.name=:tag AND tag.deleted=FALSE)
        """, "tag", filter.tag());
    clause(where, params, " AND (LOWER(a.title) LIKE :keyword ESCAPE '!' OR LOWER(a.description) LIKE :keyword ESCAPE '!')",
        "keyword", filter.keyword() == null ? null : "%" + escapeLike(filter.keyword()) + "%");
    clause(where, params, " AND a.start_time>=:from", "from", filter.from());
    clause(where, params, " AND a.start_time<=:to", "to", filter.to());
    clause(where, params, " AND u.credit_score>=:credit", "credit", filter.minCredit());
    if (ranked != null) {
      if (ranked.isEmpty()) {
        return new Rows(0, List.of());
      }
      clause(where, params, " AND a.id IN (:ranked)", "ranked", ranked);
    }
    String order = switch (filter.sort()) {
      case time -> "a.start_time, a.id";
      case hot -> "a.enroll_num DESC, a.start_time, a.id";
      case credit -> "u.credit_score DESC, a.start_time, a.id";
      case distance -> {
        params.addValue("home", home == null ? Campus.OTHER.name() : home.name());
        yield "CASE WHEN a.campus=:home THEN 0 WHEN a.campus='OTHER' THEN 2 ELSE 1 END, a.start_time, a.id";
      }
    };
    return rows(where.toString(), params, order, page);
  }

  Rows mine(long user, Role role, Page page) {
    String where = role == Role.published ? "a.publisher_id=:user AND a.deleted=FALSE" : """
        a.deleted=FALSE AND a.publisher_id<>:user AND EXISTS (SELECT 1 FROM t_signup s
          WHERE s.activity_id=a.id AND s.user_id=:user)
        """;
    return rows(where, new MapSqlParameterSource("user", user), "a.create_time DESC, a.id DESC", page);
  }

  Rows favorites(long user, Page page, LocalDateTime now) {
    return rows(PUBLIC + " AND EXISTS (SELECT 1 FROM t_favorite f WHERE f.activity_id=a.id AND f.user_id=:user)",
        new MapSqlParameterSource("user", user).addValue("now", now), "a.start_time, a.id", page);
  }

  void favorite(long user, long activity, LocalDateTime now) {
    db.sql("""
        INSERT INTO t_favorite (user_id,activity_id,create_time) VALUES (:user,:id,:now)
        ON DUPLICATE KEY UPDATE create_time=t_favorite.create_time
        """).param("user", user).param("id", activity).param("now", now).update();
  }

  void status(long id, Status status, LocalDateTime now) {
    db.sql("UPDATE t_activity SET status=:status, update_time=:now WHERE id=:id")
        .param("status", status.name()).param("now", now).param("id", id).update();
  }

  void signToken(long id, String hash, LocalDateTime expires, LocalDateTime now) {
    db.sql("""
        UPDATE t_activity SET sign_token_hash=:hash, sign_token_expires_at=:expires, update_time=:now
          WHERE id=:id
        """).param("hash", hash).param("expires", expires).param("now", now).param("id", id).update();
  }

  void softDelete(long id, LocalDateTime now) {
    db.sql("UPDATE t_activity SET deleted=TRUE, update_time=:now WHERE id=:id")
        .param("now", now).param("id", id).update();
  }

  int changeCount(long id, int delta, LocalDateTime now) {
    return db.sql("""
        UPDATE t_activity SET enroll_num=enroll_num+:delta, update_time=:now
        WHERE id=:id AND enroll_num+:delta BETWEEN 0 AND max_num
        """).param("id", id).param("delta", delta).param("now", now).update();
  }

  void transition(long activity, Long signup, Long actor, Enum<?> before, Enum<?> after,
                  String reason, LocalDateTime now) {
    db.sql("""
        INSERT INTO t_activity_transition (activity_id,signup_id,actor_id,from_status,to_status,reason,create_time)
        VALUES (:activity,:signup,:actor,:before,:after,:reason,:now)
        """).param("activity", activity).param("signup", signup).param("actor", actor)
        .param("before", before == null ? null : before.name()).param("after", after.name())
        .param("reason", reason).param("now", now).update();
  }

  List<Long> due(LocalDateTime now, long cursor, int limit) {
    return db.sql("""
        SELECT id FROM t_activity WHERE deleted=FALSE AND id>:cursor AND (
          (status='SIGNUP' AND enroll_deadline<=:now) OR
          (status='GROUPED' AND start_time<=:now) OR (status='ONGOING' AND end_time<=:now))
        ORDER BY id LIMIT :limit
        """).param("now", now).param("cursor", cursor).param("limit", limit).query(Long.class).list();
  }

  private Rows rows(String where, MapSqlParameterSource args, String order, Page page) {
    String from = " FROM t_activity a JOIN t_user u ON u.id=a.publisher_id AND u.deleted=FALSE WHERE " + where;
    long total = db.sql("SELECT COUNT(*)" + from).paramSource(args).query(Long.class).single();
    List<Activity> list = db.sql("SELECT a.*" + from + " ORDER BY " + order + " LIMIT :size OFFSET :offset")
        .paramSource(args.addValue("size", page.size()).addValue("offset", page.offset()))
        .query(ActivityMapper::activityRow).list();
    return new Rows(total, list);
  }

  private static void clause(StringBuilder where, MapSqlParameterSource args, String sql, String key, Object value) {
    if (value != null) {
      where.append(sql);
      args.addValue(key, value);
    }
  }

  private static String escapeLike(String keyword) {
    return keyword.toLowerCase(java.util.Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
  }

  private static MapSqlParameterSource writeParams(ActivityRequests.Write req, ActivityValidator.Times times,
                                                 LocalDateTime now, LocalDateTime submitted) {
    return new MapSqlParameterSource("title", req.title()).addValue("type", req.type().name())
        .addValue("description", req.description()).addValue("campus", req.campus().name())
        .addValue("place", req.place()).addValue("placeNote", req.placeNote())
        .addValue("start", times.start()).addValue("end", times.end()).addValue("deadline", times.deadline())
        .addValue("min", req.minNum()).addValue("max", req.maxNum()).addValue("confirm", Boolean.TRUE.equals(req.needConfirm()))
        .addValue("status", req.status().name()).addValue("now", now).addValue("submitted", submitted);
  }

  static LocalDateTime date(ResultSet rs, String column) throws SQLException {
    return rs.getObject(column, LocalDateTime.class);
  }

  private static Activity activityRow(ResultSet rs, int row) throws SQLException {
    return new Activity(rs.getLong("id"), rs.getLong("publisher_id"), rs.getString("title"),
        Type.valueOf(rs.getString("type")), rs.getString("description"), Campus.valueOf(rs.getString("campus")),
        rs.getString("place"), rs.getString("place_note"), date(rs, "start_time"), date(rs, "end_time"),
        date(rs, "enroll_deadline"), rs.getInt("min_num"), rs.getInt("max_num"), rs.getInt("enroll_num"),
        rs.getBoolean("need_confirm"), Status.valueOf(rs.getString("status")), rs.getBoolean("deleted"),
        rs.getString("sign_token_hash"), date(rs, "sign_token_expires_at"));
  }

  record Rows(long total, List<Activity> items) {}
}
