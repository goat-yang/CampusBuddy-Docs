package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.activity.Activity;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.auth.UserTagLink;
import com.shu.campusbuddy.auth.UserTagRepository;
import com.shu.campusbuddy.common.BeijingTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Users, tokens and activities for the reco tests, without going through OTP mail. */
final class RecoTestSupport {

  private static final AtomicInteger SEQ = new AtomicInteger(1);

  private final UserRepository users;
  private final UserTagRepository userTags;
  private final JwtService jwt;
  private final ActivityRepository activities;
  private final JdbcTemplate jdbc;
  private final MockMvc mockMvc;

  RecoTestSupport(
      UserRepository users,
      UserTagRepository userTags,
      JwtService jwt,
      ActivityRepository activities,
      JdbcTemplate jdbc,
      MockMvc mockMvc) {
    this.users = users;
    this.userTags = userTags;
    this.jwt = jwt;
    this.activities = activities;
    this.jdbc = jdbc;
    this.mockMvc = mockMvc;
  }

  static void clearAll(JdbcTemplate jdbc) {
    for (String table :
        java.util.List.of(
            "t_signup",
            "t_favorite",
            "t_activity_tag",
            "t_activity_image",
            "t_upload",
            "t_activity",
            "t_idempotency",
            "t_reco_event",
            "t_reco_invite",
            "t_user_tag",
            "t_user")) {
      jdbc.execute("delete from " + table);
    }
    jdbc.execute("update t_reco_config set w_tag=0.28, w_time=0.18, w_geo=0.15, w_credit=0.13,"
        + " w_hot=0.12, w_cf=0.14, recall_size=300, cache_ttl_sec=600 where id=1");
  }

  UserAccount user(String campus, int creditScore) {
    UserAccount user = new UserAccount();
    user.setCampusId("26" + String.format("%06d", SEQ.getAndIncrement()));
    user.setNickname("推荐" + SEQ.getAndIncrement());
    user.setCreditScore(creditScore);
    user.setRole("USER");
    user.setCampus(campus);
    user.setAccountStatus("NORMAL");
    user.setAffiliation("DEMO");
    return users.save(user);
  }

  UserAccount userWithTags(String campus, Long... tagIds) {
    UserAccount user = user(campus, 100);
    int sort = 0;
    for (Long tagId : tagIds) {
      UserTagLink link = new UserTagLink();
      link.setUserId(user.getId());
      link.setTagId(tagId);
      link.setSortNo(sort++);
      link.setCreateTime(LocalDateTime.now(BeijingTime.ZONE));
      userTags.save(link);
    }
    return user;
  }

  UserAccount admin() {
    UserAccount user = user("BAOSHAN", 100);
    user.setRole("ADMIN");
    return users.save(user);
  }

  String bearer(UserAccount user) {
    String token =
        jwt.sign(
            user.getId(),
            user.getRole(),
            "access",
            UUID.randomUUID().toString(),
            Instant.now().plusSeconds(3600));
    return "Bearer " + token;
  }

  /** Publishes through module B's endpoint and leaves the row PENDING, as an unaudited activity. */
  long pendingActivity(UserAccount publisher, String title, String type, long tagId, int maxNum, long plusHours)
      throws Exception {
    return publish(publisher, title, type, tagId, maxNum, plusHours, false);
  }

  /** Publishes through module B's endpoint, then moves the row to SIGNUP as an audit would. */
  long activity(UserAccount publisher, String title, String type, long tagId, int maxNum, long plusHours)
      throws Exception {
    return publish(publisher, title, type, tagId, maxNum, plusHours, true);
  }

  private long publish(
      UserAccount publisher, String title, String type, long tagId, int maxNum, long plusHours, boolean approve)
      throws Exception {
    String start =
        LocalDateTime.now(BeijingTime.ZONE).plusHours(plusHours).format(ActivityVocabulary.TIME_FORMAT);
    String deadline =
        LocalDateTime.now(BeijingTime.ZONE).plusHours(plusHours - 1).format(ActivityVocabulary.TIME_FORMAT);
    String end =
        LocalDateTime.now(BeijingTime.ZONE).plusHours(plusHours + 2).format(ActivityVocabulary.TIME_FORMAT);
    String body =
        "{\"title\":\""
            + title
            + "\",\"type\":\""
            + type
            + "\",\"tagIds\":["
            + tagId
            + "],\"description\":\"说明\",\"campus\":\"BAOSHAN\",\"place\":\"操场\","
            + "\"startTime\":\""
            + start
            + "\",\"endTime\":\""
            + end
            + "\",\"enrollDeadline\":\""
            + deadline
            + "\",\"minNum\":2,\"maxNum\":"
            + maxNum
            + ",\"imageUrls\":[],\"status\":\"PENDING\"}";
    var result =
        mockMvc
            .perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/activities")
                    .header("Authorization", bearer(publisher))
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .content(body))
            .andReturn();
    Integer id =
        com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
    long activityId = id.longValue();
    if (!approve) {
      return activityId;
    }
    Activity row = activities.findById(activityId).orElseThrow();
    row.setStatus(ActivityVocabulary.SIGNUP);
    activities.save(row);
    return activityId;
  }

  void enroll(UserAccount user, long activityId) throws Exception {
    mockMvc.perform(
        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                "/api/v1/activities/" + activityId + "/enroll")
            .header("Authorization", bearer(user))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
            .content("{\"applyMsg\":\"带我一个\"}"));
  }

  JdbcTemplate jdbc() {
    return jdbc;
  }
}
