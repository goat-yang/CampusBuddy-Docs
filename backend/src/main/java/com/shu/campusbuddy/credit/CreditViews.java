package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.auth.CreditLevels;
import com.shu.campusbuddy.auth.Masks;
import com.shu.campusbuddy.auth.UserAccount;
import java.time.LocalDateTime;
import java.util.List;

/** Response shapes. Field names, nullability and time format follow contracts/openapi.yaml exactly. */
public final class CreditViews {

  private CreditViews() {}

  /** OpenAPI CreditLog. */
  public record CreditLog(
      long id,
      int changeScore,
      int beforeScore,
      int afterScore,
      String reason,
      String bizType,
      String createTime) {}

  /** OpenAPI CreditRule data. */
  public record CreditRule(
      int init,
      int complete,
      int lateCancel,
      int noshow,
      int banPublishBelow,
      int banEnrollBelow) {}

  /** OpenAPI Notification. */
  public record Notification(
      long id, String type, String title, String content, Long bizId, boolean readFlag, String createTime) {}

  /** OpenAPI NotificationPage data, including the unread badge. */
  public record NotificationPage(long total, long unreadCount, List<Notification> list) {}

  public record ReadFlag(boolean readFlag) {}

  public record Ok(boolean ok) {

    public static Ok yes() {
      return new Ok(true);
    }
  }

  /** OpenAPI UserBrief. Never carries campus id, school email, phone or openid. */
  public record UserBrief(
      long id, String nickname, String avatar, int creditScore, String creditLevel, String college) {}

  /** OpenAPI ReviewItem. */
  public record ReviewItem(UserBrief fromUser, int score, String content, String createTime) {}

  /** OpenAPI Report. */
  public record ReportView(
      long id,
      String targetType,
      long targetId,
      String reasonType,
      String status,
      String result,
      String createTime) {}

  /** OpenAPI Me: module A exposes the same shape for GET /users/me. */
  public record Me(
      long id,
      String nickname,
      String avatar,
      int creditScore,
      String creditLevel,
      String college,
      String campusIdMasked,
      String grade,
      String major,
      String campus,
      String bio,
      String emailMasked) {}

  /** OpenAPI AdminLog. */
  public record AdminLog(
      long adminId, String module, String action, String target, String ip, String createTime) {}

  /** OpenAPI StatsOverview data. */
  public record Overview(
      long users, long dau, long todayActivities, long todayEnrolls, double groupRate, double recoCvr) {}

  /** OpenAPI StatsType item. */
  public record TypeStat(String type, long publishCount, long enrollCount, double groupRate) {}

  /** OpenAPI CreditDist data. Component names are the four contract bucket names. */
  public record CreditDistribution(long EXCELLENT, long GOOD, long NORMAL, long RESTRICTED) {}

  /** Used by the audit response, same shape as module B's status change. */
  public record StatusChange(long id, String status) {}

  /** Fixed {total, list} page data used by every paged contract in this module. */
  public record Page(long total, List<?> list) {}

  static UserBrief brief(UserAccount user) {
    int score = Math.max(0, Math.min(100, user.getCreditScore()));
    return new UserBrief(
        user.getId(), user.getNickname(), user.getAvatar(), score, CreditLevels.of(score), user.getCollege());
  }

  static Me me(UserAccount user) {
    UserBrief brief = brief(user);
    return new Me(
        brief.id(),
        brief.nickname(),
        brief.avatar(),
        brief.creditScore(),
        brief.creditLevel(),
        brief.college(),
        Masks.campusId(user.getCampusId()),
        user.getGrade(),
        user.getMajor(),
        user.getCampus(),
        user.getBio(),
        Masks.email(user.getSchoolEmail()));
  }

  static String time(LocalDateTime value) {
    return ActivityVocabulary.formatTime(value);
  }
}
