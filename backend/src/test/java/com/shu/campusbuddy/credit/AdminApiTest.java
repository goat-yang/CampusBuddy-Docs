package com.shu.campusbuddy.credit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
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

/** Contract 40 and 42: audit queue, user search, ban status, admin credit and the audit log. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminApiTest {

  @Autowired MockMvc mockMvc;
  @Autowired UserRepository users;
  @Autowired JwtService jwt;
  @Autowired JdbcTemplate jdbc;

  private CreditTestSupport support;
  private UserAccount admin;

  @BeforeEach
  void setUp() {
    CreditTestSupport.clearAll(jdbc);
    support = new CreditTestSupport(users, jwt, mockMvc, jdbc);
    admin = support.admin();
  }

  @Test
  void pendingListsActivityDetailAndPassMakesItJoinable() throws Exception {
    UserAccount host = support.user(100);
    long activityId =
        support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    mockMvc
        .perform(get("/api/v1/admin/activities/pending").header("Authorization", support.bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].id").value(activityId))
        .andExpect(jsonPath("$.data.list[0].status").value("PENDING"))
        .andExpect(jsonPath("$.data.list[0].description").value("轻松慢跑 5 公里"))
        .andExpect(jsonPath("$.data.list[0].publisherProfile.nickname").value(host.getNickname()))
        .andExpect(jsonPath("$.data.list[0].waitNum").value(0))
        .andExpect(jsonPath("$.data.list[0].needConfirm").value(false))
        .andExpect(jsonPath("$.data.list[0].images", hasSize(0)));
    mockMvc
        .perform(
            post("/api/v1/admin/activities/" + activityId + "/audit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"PASS\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value(activityId))
        .andExpect(jsonPath("$.data.status").value("SIGNUP"));
    assertEquals("SIGNUP", statusOf(activityId));
    assertEquals(1, support.adminLogCount("ACTIVITY", "AUDIT_PASS"));
    mockMvc
        .perform(get("/api/v1/admin/activities/pending").header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(0));
  }

  @Test
  void rejectStoresTheReasonAndASecondAuditConflicts() throws Exception {
    UserAccount host = support.user(100);
    long activityId =
        support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    mockMvc
        .perform(
            post("/api/v1/admin/activities/" + activityId + "/audit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"REJECT\",\"reason\":\"信息不完整\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("REJECTED"));
    assertEquals("REJECTED", statusOf(activityId));
    String reason =
        jdbc.queryForObject(
            "select reject_reason from t_activity where id = ?", String.class, activityId);
    assertEquals("信息不完整", reason);
    assertEquals(1, support.adminLogCount("ACTIVITY", "AUDIT_REJECT"));
    mockMvc
        .perform(
            post("/api/v1/admin/activities/" + activityId + "/audit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"PASS\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40901));
  }

  @Test
  void rejectedActivityDisappearsFromThePublicListImmediately() throws Exception {
    UserAccount host = support.user(100);
    UserAccount viewer = support.user(100);
    long visibleId =
        support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, visibleId);
    long rejectedId =
        support.publish(host, "宝山晨跑", CreditTestSupport.at(6), CreditTestSupport.at(5), 8);
    mockMvc
        .perform(
            post("/api/v1/admin/activities/" + rejectedId + "/audit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"REJECT\",\"reason\":\"信息不完整\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("REJECTED"));

    mockMvc
        .perform(get("/api/v1/activities").header("Authorization", support.bearer(viewer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].id").value(visibleId));
    mockMvc
        .perform(get("/api/v1/activities/" + rejectedId).header("Authorization", support.bearer(viewer)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value(40400));
    // The publisher may still see their own rejected activity, but nobody else can.
    mockMvc
        .perform(get("/api/v1/activities/" + rejectedId).header("Authorization", support.bearer(host)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("REJECTED"));
  }

  @Test
  void auditRejectsNormalUsersUnknownFieldsAndBadActions() throws Exception {
    UserAccount host = support.user(100);
    long activityId =
        support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    mockMvc
        .perform(get("/api/v1/admin/activities/pending").header("Authorization", support.bearer(host)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300));
    mockMvc
        .perform(
            post("/api/v1/admin/activities/" + activityId + "/audit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"PASS\",\"unknown\":1}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("unknown")));
    mockMvc
        .perform(
            post("/api/v1/admin/activities/" + activityId + "/audit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"APPROVE\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.data.field").value("action"));
  }

  @Test
  void userSearchReturnsTheMeShapeAndAppliesFilters() throws Exception {
    UserAccount xiaoming = support.student(80, "小明", "计算机学院");
    UserAccount xiaohong = support.student(95, "小红", "外国语学院");
    mockMvc
        .perform(
            get("/api/v1/admin/users")
                .param("nickname", "小明")
                .header("Authorization", support.bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].nickname").value("小明"))
        .andExpect(jsonPath("$.data.list[0].creditScore").value(80))
        .andExpect(jsonPath("$.data.list[0].creditLevel").value("GOOD"))
        .andExpect(jsonPath("$.data.list[0].status").value("NORMAL"))
        .andExpect(jsonPath("$.data.list[0].campusIdMasked", matchesPattern("^.{4}\\*{4}$")))
        .andExpect(jsonPath("$.data.list[0].emailMasked", containsString("****@shu.edu.cn")))
        .andExpect(jsonPath("$.data.list[0].campusId").doesNotExist())
        .andExpect(jsonPath("$.data.list[0].schoolEmail").doesNotExist());
    mockMvc
        .perform(
            get("/api/v1/admin/users")
                .param("college", "外国语")
                .header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].id").value(xiaohong.getId()));
    mockMvc
        .perform(
            get("/api/v1/admin/users")
                .param("creditMin", "90")
                .header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].id").value(xiaohong.getId()));
    mockMvc
        .perform(get("/api/v1/admin/users").header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(2));
    mockMvc
        .perform(
            get("/api/v1/admin/users")
                .param("creditMax", "85")
                .header("Authorization", support.bearer(admin)))
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].id").value(xiaoming.getId()));
    mockMvc
        .perform(
            get("/api/v1/admin/users")
                .param("creditMin", "abc")
                .header("Authorization", support.bearer(admin)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001));
  }

  @Test
  void banStatusIsValidatedAndBlocksPublishing() throws Exception {
    UserAccount bob = support.user(100);
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/status")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"BANNED_PUBLISH\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.ok").value(true));
    assertEquals(
        "BANNED_PUBLISH",
        jdbc.queryForObject(
            "select account_status from t_user where id = ?", String.class, bob.getId()));
    assertEquals(1, support.adminLogCount("USER", "STATUS"));
    mockMvc
        .perform(
            post("/api/v1/activities")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    CreditTestSupport.body("宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 2, 8, false)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300));
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/status")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"BANNED_ENROLL\"}"))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/api/v1/users/me").header("Authorization", support.bearer(bob)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("BANNED_ENROLL"));
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/status")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"BANNED_ALL\"}"))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/api/v1/users/me").header("Authorization", support.bearer(bob)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message", containsString("账号已封禁")));
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/status")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"SUPER\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.data.field").value("status"));
  }

  @Test
  void adminLogsListNewestFirst() throws Exception {
    UserAccount bob = support.student(70, "小明", "计算机学院");
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/credit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"delta\":10,\"reason\":\"活动奖励\"}"))
        .andExpect(status().isOk());
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/status")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"BANNED_ENROLL\"}"))
        .andExpect(status().isOk());
    // The manual credit went through the ledger, not a raw score update.
    assertEquals(80, support.score(bob.getId()));
    assertEquals(80L, support.ledgerSum(bob.getId()));
    mockMvc
        .perform(get("/api/v1/admin/logs").header("Authorization", support.bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(2))
        .andExpect(jsonPath("$.data.list[0].module").value("USER"))
        .andExpect(jsonPath("$.data.list[0].action").value("STATUS"))
        .andExpect(jsonPath("$.data.list[0].target").value(String.valueOf(bob.getId())))
        .andExpect(jsonPath("$.data.list[0].targetText", containsString("小明")))
        .andExpect(jsonPath("$.data.list[0].adminId").value(admin.getId()))
        .andExpect(jsonPath("$.data.list[0].adminName").isNotEmpty())
        .andExpect(jsonPath("$.data.list[0].ip").isNotEmpty())
        .andExpect(jsonPath("$.data.list[0].createTime", matchesPattern("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
        .andExpect(jsonPath("$.data.list[1].action").value("CREDIT"));
  }

  private String statusOf(long activityId) {
    return jdbc.queryForObject("select activity_status from t_activity where id = ?", String.class, activityId);
  }
}
