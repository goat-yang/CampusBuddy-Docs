package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.CreditLevels;
import com.shu.campusbuddy.auth.UserAccount;
import java.time.LocalDateTime;
import java.util.List;

/** Response shapes. Field names and nullability follow contracts/openapi.yaml exactly. */
public final class ActivityViews {

  private ActivityViews() {}

  /** OpenAPI UserBrief. Never carries campus id, school email, phone or openid. */
  public record ActorBrief(
      long id, String nickname, String avatar, int creditScore, String creditLevel, String college) {}

  public record Card(
      long id,
      String title,
      String type,
      List<String> tags,
      String campus,
      String place,
      String startTime,
      String endTime,
      String enrollDeadline,
      int minNum,
      int maxNum,
      int enrollNum,
      int remainCount,
      String status,
      String cover,
      ActorBrief publisher,
      String reason) {}

  public record Detail(
      long id,
      String title,
      String type,
      List<String> tags,
      String campus,
      String place,
      String startTime,
      String endTime,
      String enrollDeadline,
      int minNum,
      int maxNum,
      int enrollNum,
      int remainCount,
      String status,
      String cover,
      ActorBrief publisher,
      String reason,
      String description,
      List<String> images,
      ActorBrief publisherProfile,
      String myEnrollmentStatus,
      int waitNum,
      boolean needConfirm,
      boolean allowWaitlist,
      boolean pinRequested) {

    public Card card() {
      return new Card(
          id, title, type, tags, campus, place, startTime, endTime, enrollDeadline, minNum, maxNum,
          enrollNum, remainCount, status, cover, publisher, reason);
    }
  }

  public record Enrollment(
      long id, long activityId, ActorBrief user, String status, String applyMsg, String signupTime) {}

  public record Created(long id, String status) {}

  public record StatusChange(long id, String status) {}

  public record Enrolled(long enrollmentId, String status, int remainCount) {}

  public record Canceled(int remainCount, Long promotedUserId) {}

  public record Finished(int marked, int unsettled) {}

  public record Signed(boolean signed) {}

  public record Favorited(boolean favorited) {}

  public record Uploaded(String url) {}

  public record Page(long total, List<?> list) {}

  public record ListOnly(List<?> list) {}

  static ActorBrief actor(UserAccount user) {
    int score = Math.max(0, Math.min(100, user.getCreditScore()));
    return new ActorBrief(
        user.getId(), user.getNickname(), user.getAvatar(), score, CreditLevels.of(score), user.getCollege());
  }

  record Seats(int enrollNum, int remainCount, int waitNum) {}

  static Seats seats(int maxNum, int enrollNum, int waitNum) {
    int bounded = Math.max(0, enrollNum);
    return new Seats(bounded, Math.max(0, maxNum - bounded), Math.max(0, waitNum));
  }

  static Card card(
      Activity activity, ActorBrief publisher, List<String> tags, Seats seats, String cover, String reason) {
    return new Card(
        activity.getId(),
        activity.getTitle(),
        activity.getType(),
        tags,
        activity.getCampus(),
        activity.getPlace(),
        ActivityVocabulary.formatTime(activity.getStartTime()),
        ActivityVocabulary.formatTime(activity.getEndTime()),
        ActivityVocabulary.formatTime(activity.getEnrollDeadline()),
        activity.getMinNum(),
        activity.getMaxNum(),
        seats.enrollNum(),
        seats.remainCount(),
        activity.getStatus(),
        cover,
        publisher,
        reason);
  }

  static String time(LocalDateTime value) {
    return ActivityVocabulary.formatTime(value);
  }
}
