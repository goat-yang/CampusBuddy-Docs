package com.shu.campusbuddy.activity;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;

import static com.shu.campusbuddy.activity.ActivityModel.*;

final class ActivityViews {
  private ActivityViews() {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  record UserBrief(long id, String nickname, String avatar, int creditScore, String creditLevel,
                   String college) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  record Card(long id, String title, Type type, List<String> tags, Campus campus, String place,
              String startTime, String endTime, String enrollDeadline, int minNum, int maxNum,
              int enrollNum, int remainCount, Status status, String cover, UserBrief publisher,
              String reason) {}

  @JsonInclude(JsonInclude.Include.ALWAYS)
  record Detail(@JsonUnwrapped Card card, String description, List<String> images,
                UserBrief publisherProfile, SignupStatus myEnrollmentStatus, int waitNum,
                boolean needConfirm) {}

  record PageResult<T>(long total, List<T> list) {}
  record CardList(List<Card> list) {}
  record ActivityStatus(long id, Status status) {}
  record Enrollment(long id, long activityId, UserBrief user, SignupStatus status,
                    String applyMsg, String signupTime) {}
  record Enrolled(long enrollmentId, SignupStatus status, int remainCount) {}
  record Canceled(int remainCount, @JsonInclude(JsonInclude.Include.NON_NULL) Long promotedUserId) {}
  record Signed(boolean signed) {}
  record Finished(int marked, int unsettled) {}
  record Uploaded(String url) {}
  record Favorited(boolean favorited) {}
}
