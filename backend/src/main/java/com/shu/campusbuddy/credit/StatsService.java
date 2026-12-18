package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.auth.CreditLevels;
import com.shu.campusbuddy.common.BeijingTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Admin dashboard numbers (contract 42). Every number is aggregated by the backend from the real
 * tables, so the two clients never sum anything themselves (SE-03). Only fixed internal status
 * constants are inlined into the SQL; all user input arrives as bound parameters.
 */
@Service
public class StatsService {

  /** Activities that were ever published: audit passed, grouped, started, finished or offlined. */
  private static final List<String> PUBLISHED_STATUSES =
      List.of(
          ActivityVocabulary.SIGNUP,
          ActivityVocabulary.GROUPED,
          ActivityVocabulary.ONGOING,
          ActivityVocabulary.FINISHED,
          ActivityVocabulary.OFFLINE);

  private static final List<String> GROUPED_STATUSES =
      List.of(ActivityVocabulary.GROUPED, ActivityVocabulary.ONGOING, ActivityVocabulary.FINISHED);

  /** Enrollment records that still represent a participation attempt. */
  private static final List<String> ENROLLED_STATUSES =
      List.of(
          ActivityVocabulary.APPLYING,
          ActivityVocabulary.APPROVED,
          ActivityVocabulary.WAITLIST,
          ActivityVocabulary.DONE,
          ActivityVocabulary.NOSHOW,
          ActivityVocabulary.UNSETTLED);

  private final JdbcTemplate jdbc;

  public StatsService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public CreditViews.Overview overview() {
    LocalDateTime from = LocalDate.now(BeijingTime.ZONE).atStartOfDay();
    LocalDateTime to = from.plusDays(1);
    long users = count("select count(*) from t_user where deleted = false");
    // DAU in this course project is "distinct users who created a signup today".
    long dau =
        count(
            "select count(distinct user_id) from t_signup where signup_time >= ? and signup_time < ?",
            from,
            to);
    long todayActivities =
        count(
            "select count(*) from t_activity where deleted = false and create_time >= ? and create_time < ?",
            from,
            to);
    long todayEnrolls =
        count("select count(*) from t_signup where signup_time >= ? and signup_time < ?", from, to);
    long published =
        count(
            "select count(*) from t_activity where deleted = false and activity_status in "
                + in(PUBLISHED_STATUSES));
    long grouped =
        count(
            "select count(*) from t_activity where deleted = false and activity_status in "
                + in(GROUPED_STATUSES));
    LocalDateTime last7 = from.minusDays(6);
    LocalDateTime last30 = from.minusDays(29);
    long last7Activities = countBetweenActivity(last7, to);
    long last30Activities = countBetweenActivity(last30, to);
    long last7Enrolls = countBetweenSignup(last7, to);
    long last30Enrolls = countBetweenSignup(last30, to);
    return new CreditViews.Overview(
        users,
        dau,
        todayActivities,
        todayEnrolls,
        ratio(grouped, published),
        recoCvr(),
        last7Activities,
        last30Activities,
        last7Enrolls,
        last30Enrolls,
        eventCount("EXPOSE"),
        eventCount("CLICK"),
        count("select count(*) from t_browse_log"));
  }

  private long eventCount(String type) {
    try {
      return count("select count(*) from t_reco_event where event_type = ?", type);
    } catch (DataAccessException ex) {
      return 0L;
    }
  }

  private long countBetweenActivity(LocalDateTime from, LocalDateTime to) {
    return count(
        "select count(*) from t_activity where deleted = false and create_time >= ? and create_time < ?",
        from,
        to);
  }

  private long countBetweenSignup(LocalDateTime from, LocalDateTime to) {
    return count("select count(*) from t_signup where signup_time >= ? and signup_time < ?", from, to);
  }

  public List<CreditViews.TypeStat> activityType() {
    Map<String, Long> published =
        byType(
            "select activity_type, count(*) from t_activity where deleted = false"
                + " and activity_status in "
                + in(PUBLISHED_STATUSES)
                + " group by activity_type");
    Map<String, Long> grouped =
        byType(
            "select activity_type, count(*) from t_activity where deleted = false"
                + " and activity_status in "
                + in(GROUPED_STATUSES)
                + " group by activity_type");
    Map<String, Long> enrolled =
        byType(
            "select a.activity_type, count(*) from t_signup s join t_activity a on a.id = s.activity_id"
                + " where a.deleted = false and s.signup_status in "
                + in(ENROLLED_STATUSES)
                + " group by a.activity_type");
    return ActivityVocabulary.TYPES.stream()
        .sorted()
        .map(
            type ->
                new CreditViews.TypeStat(
                    type,
                    published.getOrDefault(type, 0L),
                    enrolled.getOrDefault(type, 0L),
                    ratio(grouped.getOrDefault(type, 0L), published.getOrDefault(type, 0L))))
        .toList();
  }

  public CreditViews.CreditDistribution creditDistribution() {
    List<Integer> scores =
        jdbc.queryForList("select credit_score from t_user where deleted = false", Integer.class);
    long excellent = 0;
    long good = 0;
    long normal = 0;
    long restricted = 0;
    for (Integer score : scores) {
      // One source of bucket thresholds: module A's CreditLevels.
      switch (CreditLevels.of(score == null ? 0 : score)) {
        case "EXCELLENT" -> excellent++;
        case "GOOD" -> good++;
        case "NORMAL" -> normal++;
        default -> restricted++;
      }
    }
    return new CreditViews.CreditDistribution(excellent, good, normal, restricted);
  }

  /**
   * Recommendation conversion = SIGNUP events / EXPOSE events. Module C owns t_reco_event
   * (V3__c_reco.sql) and this branch never creates it; while that table is absent the query fails
   * and the dashboard honestly reports 0.0 instead of failing.
   */
  private double recoCvr() {
    try {
      long exposes = count("select count(*) from t_reco_event where event_type = 'EXPOSE'");
      long signups = count("select count(*) from t_reco_event where event_type = 'SIGNUP'");
      return ratio(signups, exposes);
    } catch (DataAccessException ex) {
      return 0.0;
    }
  }

  private Map<String, Long> byType(String sql) {
    Map<String, Long> out = new HashMap<>();
    for (Object[] row : jdbc.query(sql, (rs, rowNum) -> new Object[] {rs.getString(1), rs.getLong(2)})) {
      out.put((String) row[0], (Long) row[1]);
    }
    return out;
  }

  private long count(String sql, Object... args) {
    Long value = jdbc.queryForObject(sql, Long.class, args);
    return value == null ? 0L : value;
  }

  /** Status lists are compile-time constants, never caller text, so this inlining is safe (SE-06). */
  private static String in(List<String> statuses) {
    return "('" + String.join("','", statuses) + "')";
  }

  /** Ratio rounded to four decimals; an empty denominator is 0.0, never a NaN in JSON. */
  private static double ratio(long numerator, long denominator) {
    if (denominator <= 0) {
      return 0.0;
    }
    return Math.round(numerator * 10000.0 / denominator) / 10000.0;
  }
}
