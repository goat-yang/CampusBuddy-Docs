package com.shu.campusbuddy.credit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Contracts 36-39 and 41: reviews, report tickets and admin report handling (FR-M9). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewReportApiTest {

  @Autowired MockMvc mockMvc;
  @Autowired UserRepository users;
  @Autowired JwtService jwt;
  @Autowired JdbcTemplate jdbc;

  private CreditTestSupport support;
  private UserAccount admin;
  private UserAccount host;
  private UserAccount bob;
  private UserAccount carol;
  private long activityId;

  @BeforeEach
  void setUp() throws Exception {
    CreditTestSupport.clearAll(jdbc);
    support = new CreditTestSupport(users, jwt, mockMvc, jdbc);
    admin = support.admin();
    host = support.user(100);
    bob = support.user(90);
    carol = support.user(90);
    activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.markReviewable(activityId, bob.getId());
  }

  @Test
  void participantReviewsOnceAndTheListUsesBeijingTime() throws Exception {
    String body =
        "{\"activityId\":" + activityId + ",\"score\":5,\"content\":\"活动组织得很好\",\"tags\":[\"友好\",\"准时\"]}";
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.ok").value(true));
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40901));
    mockMvc
        .perform(
            get("/api/v1/activities/" + activityId + "/reviews")
                .header("Authorization", support.bearer(host)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].fromUser.id").value(bob.getId()))
        .andExpect(jsonPath("$.data.list[0].fromUser.nickname").value(bob.getNickname()))
        .andExpect(jsonPath("$.data.list[0].score").value(5))
        .andExpect(jsonPath("$.data.list[0].content").value("活动组织得很好"))
        .andExpect(jsonPath("$.data.list[0].createTime", matchesPattern("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")));
  }

  @Test
  void nonParticipantCannotReview() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(carol))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"activityId\":" + activityId + ",\"score\":5,\"content\":\"没参加也来评\",\"tags\":[]}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("已确认完成")));
  }

  @Test
  void invalidScoreAndUnknownFieldAnswer40001() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"activityId\":" + activityId + ",\"score\":6,\"content\":\"太好了\",\"tags\":[]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.data.field").value("score"));
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"activityId\":" + activityId + ",\"score\":5,\"content\":\"太好了\",\"tags\":[],\"extra\":1}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("extra")));
  }

  @Test
  void targetedReviewIsLimitedPerTarget() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"activityId\":" + activityId + ",\"toUserId\":" + host.getId()
                        + ",\"score\":4,\"content\":\"发起人很负责\",\"tags\":[]}"))
        .andExpect(status().isOk());
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"activityId\":" + activityId + ",\"toUserId\":" + host.getId()
                        + ",\"score\":4,\"content\":\"再评一次\",\"tags\":[]}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40901));
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"activityId\":" + activityId + ",\"toUserId\":999999,\"score\":4,\"content\":\"不存在的人\",\"tags\":[]}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value(40400));
  }

  @Test
  void reportTicketIsVisibleToItsReporterOnly() throws Exception {
    long reportId = createReport(bob, activityId);
    mockMvc
        .perform(get("/api/v1/reports/" + reportId).header("Authorization", support.bearer(bob)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.targetType").value("ACTIVITY"))
        .andExpect(jsonPath("$.data.targetId").value(activityId))
        .andExpect(jsonPath("$.data.reasonType").value("FAKE"))
        .andExpect(jsonPath("$.data.status").value("PENDING"))
        .andExpect(jsonPath("$.data.result").value(nullValue()))
        .andExpect(jsonPath("$.data.createTime", matchesPattern("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")));
    mockMvc
        .perform(get("/api/v1/reports/" + reportId).header("Authorization", support.bearer(carol)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value(40400));
    mockMvc
        .perform(get("/api/v1/admin/reports").header("Authorization", support.bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].status").value("PENDING"));
  }

  @Test
  void adminHandlesTheTicketAndASecondHandleConflicts() throws Exception {
    long reportId = createReport(bob, activityId);
    mockMvc
        .perform(
            patch("/api/v1/admin/reports/" + reportId)
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"CONFIRM\",\"result\":\"已核实，活动已下架\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.ok").value(true));
    assertEquals(1, support.adminLogCount("REPORT", "CONFIRM"));
    MvcResult mine = support.fetch(bob, "/api/v1/reports/" + reportId);
    assertEquals("CONFIRMED", CreditTestSupport.text(mine, "$.data.status"));
    assertEquals("已核实，活动已下架", CreditTestSupport.text(mine, "$.data.result"));
    mockMvc
        .perform(get("/api/v1/admin/reports?status=CONFIRMED").header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].status").value("CONFIRMED"));
    mockMvc
        .perform(get("/api/v1/admin/reports?status=PENDING").header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(0));
    mockMvc
        .perform(get("/api/v1/admin/reports?status=DENIED").header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(0));
    mockMvc
        .perform(get("/api/v1/admin/reports?status=PROCESSING").header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(0));
    mockMvc
        .perform(
            patch("/api/v1/admin/reports/" + reportId)
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"DENY\",\"result\":\"再处理一次\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40901));
  }

  @Test
  void reportCreationReplaysTheFirstResultAndRejectsAChangedBody() throws Exception {
    String key = UUID.randomUUID().toString();
    String body =
        "{\"targetType\":\"ACTIVITY\",\"targetId\":" + activityId
            + ",\"reasonType\":\"FAKE\",\"content\":\"活动信息与描述不符\",\"evidenceUrls\":[]}";
    MvcResult first =
        mockMvc
            .perform(
                post("/api/v1/reports")
                    .header("Authorization", support.bearer(bob))
                    .header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andExpect(status().isOk())
            .andReturn();
    long reportId = CreditTestSupport.number(first, "$.data.id");
    mockMvc
        .perform(
            post("/api/v1/reports")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value(reportId));
    assertEquals(
        1,
        jdbc.queryForObject(
            "select count(*) from t_report where reporter_id = ?", Integer.class, bob.getId()));
    mockMvc
        .perform(
            post("/api/v1/reports")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"targetType\":\"ACTIVITY\",\"targetId\":" + activityId
                        + ",\"reasonType\":\"FAKE\",\"content\":\"换一个举报理由\",\"evidenceUrls\":[]}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40905));
  }

  @Test
  void reportRejectsBadEnumsUnknownFieldsAndMissingTargets() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/reports")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"targetType\":\"COMMENT\",\"targetId\":" + activityId
                        + ",\"reasonType\":\"FAKE\",\"content\":\"理由\",\"evidenceUrls\":[]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.data.field").value("targetType"));
    mockMvc
        .perform(
            post("/api/v1/reports")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"targetType\":\"ACTIVITY\",\"targetId\":" + activityId
                        + ",\"reasonType\":\"FAKE\",\"content\":\"理由\",\"evidenceUrls\":[],\"severity\":3}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("severity")));
    mockMvc
        .perform(
            post("/api/v1/reports")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"targetType\":\"ACTIVITY\",\"targetId\":999999,\"reasonType\":\"FAKE\","
                        + "\"content\":\"理由\",\"evidenceUrls\":[]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.data.field").value("targetId"));
  }

  private long createReport(UserAccount reporter, long targetActivityId) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/v1/reports")
                    .header("Authorization", support.bearer(reporter))
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"targetType\":\"ACTIVITY\",\"targetId\":" + targetActivityId
                            + ",\"reasonType\":\"FAKE\",\"content\":\"活动信息与描述不符\",\"evidenceUrls\":[]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("PENDING"))
            .andReturn();
    return CreditTestSupport.number(result, "$.data.id");
  }
}
