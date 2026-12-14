package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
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

  public ActivityPolicy(
      @Value("${campusbuddy.credit.ban-publish-below:60}") int banPublishBelow,
      @Value("${campusbuddy.credit.ban-enroll-below:40}") int banEnrollBelow,
      @Value("${campusbuddy.activity.daily-publish-limit:3}") int dailyPublishLimit,
      @Value("${campusbuddy.activity.conflict-minutes:60}") int conflictMinutes,
      @Value("${campusbuddy.activity.late-cancel-minutes:120}") int lateCancelMinutes) {
    this.banPublishBelow = banPublishBelow;
    this.banEnrollBelow = banEnrollBelow;
    this.dailyPublishLimit = dailyPublishLimit;
    this.conflictMinutes = conflictMinutes;
    this.lateCancelMinutes = lateCancelMinutes;
  }

  public int getBanPublishBelow() {
    return banPublishBelow;
  }

  public int getBanEnrollBelow() {
    return banEnrollBelow;
  }

  public int getDailyPublishLimit() {
    return dailyPublishLimit;
  }

  public int getConflictMinutes() {
    return conflictMinutes;
  }

  public int getLateCancelMinutes() {
    return lateCancelMinutes;
  }

  /** FR-M2 daily publish cap. The contract pairs this with 429/42900, like any other rate limit. */
  public void checkDailyPublish(long publishedToday) {
    if (dailyPublishLimit > 0 && publishedToday >= dailyPublishLimit) {
      throw ApiException.rateLimited(3600);
    }
  }

  /** SE-01 / FR-M7: a low credit score blocks publishing before 60. */
  public void checkCanPublish(int creditScore) {
    if (banPublishBelow > 0 && creditScore < banPublishBelow) {
      throw ApiException.forbidden("信用分低于 " + banPublishBelow + "，暂时不能发布活动", "creditScore");
    }
  }

  /** FR-M7: a lower score blocks enrolling before 40. */
  public void checkCanEnroll(int creditScore) {
    if (banEnrollBelow > 0 && creditScore < banEnrollBelow) {
      throw ApiException.forbidden("信用分低于 " + banEnrollBelow + "，暂时不能报名", "creditScore");
    }
  }
}
