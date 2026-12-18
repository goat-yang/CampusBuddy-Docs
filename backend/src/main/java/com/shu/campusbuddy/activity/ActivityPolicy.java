package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.credit.OpsSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Thresholds module B enforces are configuration, so module D reports the same numbers from
 * GET /credit/rule instead of B and D each hard-coding their own copy.
 */
@Component
public class ActivityPolicy {

  private final int banPublishBelow;
  private final int banEnrollBelow;
  private final int dailyPublishLimit;
  private final int conflictMinutes;
  private final int lateCancelMinutes;
  private final OpsSettings settings;

  public ActivityPolicy(
      @Value("${campusbuddy.credit.ban-publish-below:60}") int banPublishBelow,
      @Value("${campusbuddy.credit.ban-enroll-below:40}") int banEnrollBelow,
      @Value("${campusbuddy.activity.daily-publish-limit:3}") int dailyPublishLimit,
      @Value("${campusbuddy.activity.conflict-minutes:60}") int conflictMinutes,
      @Value("${campusbuddy.activity.late-cancel-minutes:120}") int lateCancelMinutes,
      OpsSettings settings) {
    this.banPublishBelow = banPublishBelow;
    this.banEnrollBelow = banEnrollBelow;
    this.dailyPublishLimit = dailyPublishLimit;
    this.conflictMinutes = conflictMinutes;
    this.lateCancelMinutes = lateCancelMinutes;
    this.settings = settings;
  }

  public int getBanPublishBelow() {
    return settings.get("ban_publish_below", banPublishBelow);
  }

  public int getBanEnrollBelow() {
    return settings.get("ban_enroll_below", banEnrollBelow);
  }

  public int getDailyPublishLimit() {
    return settings.get("daily_publish_limit", dailyPublishLimit);
  }

  public int getClubDailyPublishLimit() {
    return settings.get("club_daily_publish_limit", 10);
  }

  public int getRemindMinutes() {
    return settings.get("remind_minutes", 30);
  }

  public int getConflictMinutes() {
    return conflictMinutes;
  }

  public int getLateCancelMinutes() {
    return lateCancelMinutes;
  }

  /** FR-M2 daily publish cap. The contract pairs this with 429/42900, like any other rate limit. */
  public void checkDailyPublish(long publishedToday) {
    checkDailyPublish(publishedToday, false);
  }

  public void checkDailyPublish(long publishedToday, boolean club) {
    int limit = club ? getClubDailyPublishLimit() : getDailyPublishLimit();
    if (limit > 0 && publishedToday >= limit) {
      throw ApiException.limited("publish", "今天最多发布 " + limit + " 场，请明天再试", 3600);
    }
  }

  /** SE-01 / FR-M7: a low credit score blocks publishing before 60. */
  public void checkCanPublish(int creditScore) {
    int limit = getBanPublishBelow();
    if (limit > 0 && creditScore < limit) {
      throw ApiException.creditTooLow("信用分低于 " + limit + "，暂时不能发布活动");
    }
  }

  /** FR-M7: a lower score blocks enrolling before 40. */
  public void checkCanEnroll(int creditScore) {
    int limit = getBanEnrollBelow();
    if (limit > 0 && creditScore < limit) {
      throw ApiException.creditTooLow("信用分低于 " + limit + "，暂时不能报名");
    }
  }
}
