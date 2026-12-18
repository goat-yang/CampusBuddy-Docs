package com.shu.campusbuddy.credit;

import java.util.Map;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** 后台可改的运行参数。没有记录时调用方继续使用原来的默认值。 */
@Service
public class OpsSettings {

  private final JdbcTemplate jdbc;

  public OpsSettings(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public int get(String key, int fallback) {
    try {
      Integer value =
          jdbc.queryForObject(
              "select value_int from t_ops_setting where setting_key = ?", Integer.class, key);
      return value == null ? fallback : value;
    } catch (EmptyResultDataAccessException ex) {
      return fallback;
    }
  }

  public void put(String key, int value) {
    int updated =
        jdbc.update(
            "update t_ops_setting set value_int = ?, update_time = current_timestamp where setting_key = ?",
            value,
            key);
    if (updated == 0) {
      jdbc.update("insert into t_ops_setting (setting_key, value_int) values (?, ?)", key, value);
    }
  }

  public Map<String, Integer> snapshot(int daily, int clubDaily, int banPublish, int banEnroll, int remind) {
    return Map.of(
        "dailyPublishLimit", get("daily_publish_limit", daily),
        "clubDailyPublishLimit", get("club_daily_publish_limit", clubDaily),
        "banPublishBelow", get("ban_publish_below", banPublish),
        "banEnrollBelow", get("ban_enroll_below", banEnroll),
        "remindMinutes", get("remind_minutes", remind));
  }
}
