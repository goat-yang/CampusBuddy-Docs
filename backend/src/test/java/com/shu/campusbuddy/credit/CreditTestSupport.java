package com.shu.campusbuddy.credit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.common.BeijingTime;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Builds users and tokens and drives the module A/B flows module D needs, without SMTP or WeChat.
 * Each test class empties the business tables first so it never depends on another class's rows.
 */
final class CreditTestSupport {

  private static final AtomicInteger SEQ = new AtomicInteger(1);

  private final UserRepository users;
  private final JwtService jwt;
  private final MockMvc mockMvc;
  private final JdbcTemplate jdbc;

  CreditTestSupport(UserRepository users, JwtService jwt, MockMvc mockMvc, JdbcTemplate jdbc) {
    this.users = users;
    this.jwt = jwt;
    this.mockMvc = mockMvc;
    this.jdbc = jdbc;
  }

  static void clearAll(JdbcTemplate jdbc) {
    for (String table :
        List.of(
            "t_credit_appeal",
            "t_browse_log",
            "t_signup",
            "t_favorite",
            "t_activity_tag",
            "t_activity_image",
            "t_upload",
            "t_activity",
            "t_review",
            "t_report",
            "t_message",
            "t_credit_record",
            "t_admin_op_log",
            "t_subscribe_log",
            "t_idempotency",
            "t_user")) {
      jdbc.execute("delete from " + table);
    }
  }

  private static String nextCampusId() {
    return "25" + String.format("%06d", SEQ.getAndIncrement());
  }

  UserAccount user(int creditScore) {
    return student(creditScore, "测试" + SEQ.getAndIncrement(), "计算机学院");
  }

  UserAccount student(int creditScore, String nickname, String college) {
    String campusId = nextCampusId();
    UserAccount user = new UserAccount();
    user.setCampusId(campusId);
    user.setSchoolEmail(campusId + "@shu.edu.cn");
    user.setNickname(nickname);
    user.setCollege(college);
    user.setCreditScore(creditScore);
    user.setRole("USER");
    user.setCampus("BAOSHAN");
    user.setAccountStatus("NORMAL");
    user.setAffiliation("DEMO");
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
    return LocalDateTime.now(BeijingTime.ZONE).plusHours(plusHours).format(ActivityVocabulary.TIME_FORMAT);
  }

  static String inMinutes(long plusMinutes) {
    return LocalDateTime.now(BeijingTime.ZONE)
        .plusMinutes(plusMinutes)
        .format(ActivityVocabulary.TIME_FORMAT);
  }

  static String body(
      String title, String start, String deadline, int minNum, int maxNum, boolean needConfirm) {
    String end =
        LocalDateTime.parse(start, ActivityVocabulary.TIME_FORMAT)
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
        .append("\"status\":\"PENDING\"")
        .append('}')
        .toString();
  }

  long publish(UserAccount owner, String title, String start, String deadline, int maxNum)
      throws Exception {
    return createActivity(
        body(title, start, deadline, 2, maxNum, false), owner);
  }

  long publishConfirming(UserAccount owner, String title, String start, String deadline, int maxNum)
      throws Exception {
    return createActivity(
        body(title, start, deadline, 2, maxNum, true), owner);
  }

  private long createActivity(String body, UserAccount owner) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/v1/activities")
                    .header("Authorization", bearer(owner))
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andExpect(status().isOk())
            .andReturn();
    return number(result, "$.data.id");
  }

  void approve(UserAccount admin, long activityId) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/admin/activities/" + activityId + "/audit")
                .header("Authorization", bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"PASS\"}"))
        .andExpect(status().isOk());
  }

  long enroll(UserAccount user, long activityId) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/v1/activities/" + activityId + "/enroll")
                    .header("Authorization", bearer(user))
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"applyMsg\":\"带上我\"}"))
            .andExpect(status().isOk())
            .andReturn();
    return number(result, "$.data.enrollmentId");
  }

  /** 把活动标成已结束，并把该同学标成已确认完成，评价窗口从现在起仍在 7 日内。 */
  void markReviewable(long activityId, long userId) {
    jdbc.update(
        "update t_activity set activity_status = 'FINISHED', end_time = current_timestamp where id = ?",
        activityId);
    jdbc.update(
        "update t_signup set signup_status = 'DONE' where activity_id = ? and user_id = ?",
        activityId,
        userId);
  }

  void cancel(UserAccount user, long activityId) throws Exception {
    mockMvc
        .perform(
            delete("/api/v1/activities/" + activityId + "/enroll")
                .header("Authorization", bearer(user))
                .header("Idempotency-Key", UUID.randomUUID().toString()))
        .andExpect(status().isOk());
  }

  void finish(UserAccount host, long activityId, String recordsJson) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/activities/" + activityId + "/finish")
                .header("Authorization", bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"records\":" + recordsJson + "}"))
        .andExpect(status().isOk());
  }

  void offline(UserAccount host, long activityId) throws Exception {
    mockMvc
        .perform(
            patch("/api/v1/activities/" + activityId + "/offline")
                .header("Authorization", bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"场地取消\"}"))
        .andExpect(status().isOk());
  }

  void auditEnrollment(UserAccount host, long enrollmentId, String action) throws Exception {
    mockMvc
        .perform(
            post("/api/v1/enrollments/" + enrollmentId + "/audit")
                .header("Authorization", bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"" + action + "\"}"))
        .andExpect(status().isOk());
  }

  MvcResult fetch(UserAccount user, String path) throws Exception {
    return mockMvc
        .perform(
            get(path)
                .header("Authorization", bearer(user)))
        .andExpect(status().isOk())
        .andReturn();
  }

  int score(long userId) {
    Integer value =
        jdbc.queryForObject("select credit_score from t_user where id = ?", Integer.class, userId);
    return value == null ? -1 : value;
  }

  long ledgerSum(long userId) {
    Long value =
        jdbc.queryForObject(
            "select coalesce(sum(change_score), 0) from t_credit_record where user_id = ?",
            Long.class,
            userId);
    return value == null ? 0L : value;
  }

  int ledgerCount(long userId) {
    Integer value =
        jdbc.queryForObject(
            "select count(*) from t_credit_record where user_id = ?", Integer.class, userId);
    return value == null ? 0 : value;
  }

  String latestBizType(long userId) {
    List<String> values =
        jdbc.queryForList(
            "select biz_type from t_credit_record where user_id = ? order by create_time desc, id desc",
            String.class,
            userId);
    return values.isEmpty() ? null : values.get(0);
  }

  String signupStatus(long activityId, long userId) {
    List<String> values =
        jdbc.queryForList(
            "select signup_status from t_signup where activity_id = ? and user_id = ?",
            String.class,
            activityId,
            userId);
    return values.isEmpty() ? null : values.get(0);
  }

  int messageCount(long userId) {
    Integer value =
        jdbc.queryForObject("select count(*) from t_message where user_id = ?", Integer.class, userId);
    return value == null ? 0 : value;
  }

  int adminLogCount(String module, String action) {
    Integer value =
        jdbc.queryForObject(
            "select count(*) from t_admin_op_log where module = ? and action = ?",
            Integer.class,
            module,
            action);
    return value == null ? 0 : value;
  }

  static long number(MvcResult result, String path) throws Exception {
    return ((Number) JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), path))
        .longValue();
  }

  static String text(MvcResult result, String path) throws Exception {
    return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), path);
  }
}
