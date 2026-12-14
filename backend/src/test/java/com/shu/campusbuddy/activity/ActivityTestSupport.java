package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Builds users and access tokens without going through OTP mail, so module B tests do not depend
 * on SMTP or on module A's login flow.
 */
final class ActivityTestSupport {

  private static final AtomicInteger SEQ = new AtomicInteger(1);

  private final UserRepository users;
  private final JwtService jwt;

  ActivityTestSupport(UserRepository users, JwtService jwt) {
    this.users = users;
    this.jwt = jwt;
  }

  static String campusId() {
    return "25" + String.format("%06d", SEQ.getAndIncrement());
  }

  UserAccount user(int creditScore) {
    return user(creditScore, "BAOSHAN");
  }

  UserAccount user(int creditScore, String campus) {
    UserAccount user = new UserAccount();
    user.setCampusId(campusId());
    user.setNickname("测试" + SEQ.getAndIncrement());
    user.setCreditScore(creditScore);
    user.setRole("USER");
    user.setCampus(campus);
    user.setAccountStatus("NORMAL");
    user.setAffiliation("DEMO");
    return users.save(user);
  }

  /** A user that has not bound a campus id yet: may browse, may not publish or enroll. */
  UserAccount unboundUser() {
    UserAccount user = new UserAccount();
    user.setNickname("游客" + SEQ.getAndIncrement());
    user.setCreditScore(100);
    user.setRole("USER");
    user.setAccountStatus("NORMAL");
    return users.save(user);
  }

  UserAccount admin() {
    UserAccount user = user(100);
    user.setRole("ADMIN");
    return users.save(user);
  }

  String token(UserAccount user) {
    return jwt.sign(
        user.getId(),
        user.getRole(),
        "access",
        UUID.randomUUID().toString(),
        Instant.now().plusSeconds(3600));
  }

  String bearer(UserAccount user) {
    return "Bearer " + token(user);
  }

  static String at(long plusHours) {
    return LocalDateTime.now(com.shu.campusbuddy.common.BeijingTime.ZONE)
        .plusHours(plusHours)
        .format(ActivityVocabulary.TIME_FORMAT);
  }

  /** A timestamp a whole number of hours plus some minutes from now. */
  static String at(long plusHours, long plusMinutes) {
    return LocalDateTime.now(com.shu.campusbuddy.common.BeijingTime.ZONE)
        .plusHours(plusHours)
        .plusMinutes(plusMinutes)
        .format(ActivityVocabulary.TIME_FORMAT);
  }

  static String body(String title, String start, String deadline, int minNum, int maxNum) {
    return body(title, start, deadline, minNum, maxNum, "PENDING", false);
  }

  static String body(
      String title, String start, String deadline, int minNum, int maxNum, String status, boolean needConfirm) {
    String end = LocalDateTime.parse(start, ActivityVocabulary.TIME_FORMAT)
        .plusHours(2)
        .format(ActivityVocabulary.TIME_FORMAT);
    return new StringBuilder("{")
        .append("\"title\":\"").append(title).append("\",")
        .append("\"type\":\"SPORT\",")
        .append("\"tagIds\":[2],")
        .append("\"description\":\"轻松慢跑 5 公里\",")
        .append("\"campus\":\"BAOSHAN\",")
        .append("\"place\":\"操场\",")
        .append("\"placeNote\":\"西门集合\",")
        .append("\"startTime\":\"").append(start).append("\",")
        .append("\"endTime\":\"").append(end).append("\",")
        .append("\"enrollDeadline\":\"").append(deadline).append("\",")
        .append("\"minNum\":").append(minNum).append(',')
        .append("\"maxNum\":").append(maxNum).append(',')
        .append("\"imageUrls\":[],")
        .append("\"needConfirm\":").append(needConfirm).append(',')
        .append("\"status\":\"").append(status).append("\"")
        .append('}')
        .toString();
  }
}
