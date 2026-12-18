package com.shu.campusbuddy.credit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Contract 42: every dashboard number is aggregated from the real tables. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StatsApiTest {

  @Autowired MockMvc mockMvc;
  @Autowired UserRepository users;
  @Autowired JwtService jwt;
  @Autowired JdbcTemplate jdbc;

  private CreditTestSupport support;
  private UserAccount admin;
  private UserAccount host;
  private UserAccount bob;
  private UserAccount carol;
  private UserAccount dave;

  @BeforeEach
  void setUp() {
    CreditTestSupport.clearAll(jdbc);
    support = new CreditTestSupport(users, jwt, mockMvc, jdbc);
    admin = support.admin();
    host = support.user(100);
    bob = support.user(90);
    carol = support.user(80);
    dave = support.user(70);
  }

  @Test
  void overviewCountsRealRowsAndRecoCvrDegradesToZero() throws Exception {
    long activityId =
        support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    MvcResult result = support.fetch(admin, "/api/v1/admin/stats/overview");
    String json = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    assertEquals(5L, ((Number) JsonPath.read(json, "$.data.users")).longValue());
    assertEquals(1L, ((Number) JsonPath.read(json, "$.data.dau")).longValue());
    assertEquals(1L, ((Number) JsonPath.read(json, "$.data.todayActivities")).longValue());
    assertEquals(1L, ((Number) JsonPath.read(json, "$.data.todayEnrolls")).longValue());
    assertEquals(0.0d, ((Number) JsonPath.read(json, "$.data.groupRate")).doubleValue(), 0.0001d);
    // Module C's t_reco_event is not part of this branch, so the guarded query reports 0.0.
    assertEquals(0.0d, ((Number) JsonPath.read(json, "$.data.recoCvr")).doubleValue(), 0.0001d);
  }

  @Test
  void activityTypeHasEveryTypeWithCounts() throws Exception {
    long activityId =
        support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    String json =
        support
            .fetch(admin, "/api/v1/admin/stats/activity-type")
            .getResponse()
            .getContentAsString(StandardCharsets.UTF_8);
    List<Map<String, Object>> rows = JsonPath.read(json, "$.data");
    assertEquals(ActivityVocabulary.TYPES.size(), rows.size());
    Map<String, Object> sport =
        rows.stream().filter(row -> "SPORT".equals(row.get("type"))).findFirst().orElseThrow();
    assertEquals(1, ((Number) sport.get("publishCount")).intValue());
    assertEquals(1, ((Number) sport.get("enrollCount")).intValue());
    assertEquals(0.0d, ((Number) sport.get("groupRate")).doubleValue(), 0.0001d);
    Map<String, Object> meal =
        rows.stream().filter(row -> "MEAL".equals(row.get("type"))).findFirst().orElseThrow();
    assertEquals(0, ((Number) meal.get("publishCount")).intValue());
  }

  @Test
  void creditDistributionUsesTheFourContractBuckets() throws Exception {
    MvcResult result = support.fetch(admin, "/api/v1/admin/stats/credit-distribution");
    String json = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    // EXCELLENT: admin 100, host 100, bob 90. GOOD: carol 80. NORMAL: dave 70.
    assertEquals(3L, ((Number) JsonPath.read(json, "$.data.EXCELLENT")).longValue());
    assertEquals(1L, ((Number) JsonPath.read(json, "$.data.GOOD")).longValue());
    assertEquals(1L, ((Number) JsonPath.read(json, "$.data.NORMAL")).longValue());
    assertEquals(0L, ((Number) JsonPath.read(json, "$.data.RESTRICTED")).longValue());
  }

  @Test
  void statsAreAdminOnly() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/stats/overview").header("Authorization", support.bearer(host)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300));
  }
}
