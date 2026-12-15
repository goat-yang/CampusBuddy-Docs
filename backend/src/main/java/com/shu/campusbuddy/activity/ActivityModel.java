package com.shu.campusbuddy.activity;

import java.time.LocalDateTime;

final class ActivityModel {
  private ActivityModel() {}

  enum Status { DRAFT, PENDING, REJECTED, SIGNUP, GROUPED, ONGOING, FINISHED, OFFLINE }
  enum SignupStatus { APPLYING, APPROVED, WAITLIST, REJECTED, CANCELED, NOSHOW, DONE, UNSETTLED }
  enum Type { MEAL, SPORT, STUDY, TRIP, CONTEST, FUN, OTHER }
  enum Campus { BAOSHAN, YANCHANG, JIADING, OTHER }
  enum Audit { APPROVE, REJECT, REMOVE }
  enum Sort { time, hot, credit, distance }
  enum TimeRange { tonight, tomorrow, week, custom }
  enum Role { published, enrolled }

  record Activity(
      long id, long publisherId, String title, Type type, String description, Campus campus,
      String place, String placeNote, LocalDateTime start, LocalDateTime end, LocalDateTime deadline,
      int minNum, int maxNum, int enrollNum, boolean needConfirm, Status status, boolean deleted,
      String signTokenHash, LocalDateTime signTokenExpiresAt) {
    int remain() {
      return maxNum - enrollNum;
    }
  }

  record Signup(
      long id, long activityId, long userId, SignupStatus status, String applyMsg,
      LocalDateTime signupTime, LocalDateTime signedTime) {}

  record Account(long id, String nickname, String avatar, String college, int credit,
                 String accountStatus, Campus campus, boolean campusBound) {}

  record Filter(Type type, String tag, Campus campus, String keyword, LocalDateTime from,
                LocalDateTime to, Integer minCredit, Sort sort) {}

  record Page(int number, int size) {
    long offset() {
      return ((long) number - 1) * size;
    }
  }
}
