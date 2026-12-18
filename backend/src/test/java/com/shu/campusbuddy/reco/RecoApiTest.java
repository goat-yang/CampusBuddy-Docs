package com.shu.campusbuddy.reco;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.auth.UserTagRepository;
import java.util.List;
import java.util.Map;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecoApiTest {

  @Autowired MockMvc mockMvc;
  @Autowired UserRepository users;
  @Autowired UserTagRepository userTags;
  @Autowired ActivityRepository activities;
  @Autowired JwtService jwt;
  @Autowired JdbcTemplate jdbc;

  private RecoTestSupport support;

  @BeforeEach
  void setUp() {
    RecoTestSupport.clearAll(jdbc);
    support = new RecoTestSupport(users, userTags, jwt, activities, jdbc, mockMvc);
  }

  @Test
  void feedReturnsJoinableActivitiesWithAReason() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long id = support.activity(host, "宝山夜跑", "SPORT", 2L, 8, 6);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    MvcResult result =
        mockMvc
            .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.degraded").value(false))
            .andExpect(jsonPath("$.data.batchId").isNotEmpty())
            .andExpect(jsonPath("$.data.list", hasSize(1)))
            .andReturn();
    String json = result.getResponse().getContentAsString();
    assertEquals(Integer.valueOf((int) id), JsonPath.read(json, "$.data.list[0].id"));
    Object reason = JsonPath.read(json, "$.data.list[0].reason");
    assertNotNull(reason);
    assertFalse(reason.toString().isBlank());
  }

  @Test
  void feedNeverShowsUnapprovedOrAlreadyJoinedActivities() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long approved = support.activity(host, "宝山夜跑", "SPORT", 2L, 4, 6);
    support.pendingActivity(host, "待审活动", "STUDY", 3L, 4, 7);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    support.enroll(fan, approved);
    MvcResult result =
        mockMvc
            .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
            .andExpect(status().isOk())
            .andReturn();
    List<Integer> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.data.list[*].id");
    assertTrue(ids.stream().noneMatch(value -> value == (int) approved));
    assertEquals(0, ids.size(), "the pending activity and the joined one are both excluded");
  }

  @Test
  void aBadSceneIsRejected() throws Exception {
    UserAccount fan = support.user("BAOSHAN", 100);
    mockMvc
        .perform(get("/api/v1/reco/for-you").param("scene", "party").header("Authorization", support.bearer(fan)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.data.field").value("scene"));
  }

  @Test
  void reasonsExposeAllSixFactors() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long id = support.activity(host, "宝山夜跑", "SPORT", 2L, 8, 6);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    mockMvc
        .perform(get("/api/v1/reco/reasons/" + id).header("Authorization", support.bearer(fan)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.reason").isNotEmpty())
        .andExpect(jsonPath("$.data.factors.tag").isNumber())
        .andExpect(jsonPath("$.data.factors.time").isNumber())
        .andExpect(jsonPath("$.data.factors.geo").isNumber())
        .andExpect(jsonPath("$.data.factors.credit").isNumber())
        .andExpect(jsonPath("$.data.factors.hot").isNumber())
        .andExpect(jsonPath("$.data.factors.cf").isNumber());
  }

  @Test
  void similarExcludesTheActivityItself() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long first = support.activity(host, "宝山夜跑", "SPORT", 2L, 8, 6);
    support.activity(host, "宝山晨跑", "SPORT", 2L, 8, 8);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    MvcResult result =
        mockMvc
            .perform(get("/api/v1/reco/similar/" + first).header("Authorization", support.bearer(fan)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.list", hasSize(1)))
            .andReturn();
    Integer onlyId = JsonPath.read(result.getResponse().getContentAsString(), "$.data.list[0].id");
    assertFalse(onlyId == (int) first);
  }

  @Test
  void eventsAreRecordedWithTheShownScore() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long id = support.activity(host, "宝山夜跑", "SPORT", 2L, 8, 6);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    MvcResult feed =
        mockMvc
            .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
            .andExpect(status().isOk())
            .andReturn();
    String batchId = JsonPath.read(feed.getResponse().getContentAsString(), "$.data.batchId");
    mockMvc
        .perform(
            post("/api/v1/reco/event")
                .header("Authorization", support.bearer(fan))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"batchId\":\""
                        + batchId
                        + "\",\"activityId\":"
                        + id
                        + ",\"eventType\":\"CLICK\",\"position\":0,\"scene\":\"home\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.ok").value(true));
    List<Map<String, Object>> rows = jdbc.queryForList("select * from t_reco_event");
    assertEquals(1, rows.size());
    assertEquals("CLICK", rows.get(0).get("event_type"));
    assertNotNull(rows.get(0).get("score"), "the score shown in the batch is stored with the event");
    mockMvc
        .perform(
            post("/api/v1/reco/event")
                .header("Authorization", support.bearer(fan))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"batchId\":\"b\",\"activityId\":1,\"eventType\":\"NOPE\",\"position\":0,"
                        + "\"scene\":\"home\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001));
  }

  @Test
  void refreshClearsTheUsersCachedFeed() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    support.activity(host, "宝山夜跑", "SPORT", 2L, 8, 6);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    mockMvc
        .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
        .andExpect(jsonPath("$.data.list", hasSize(1)));
    // A newly approved activity stays hidden until the cache is dropped.
    support.activity(host, "宝山晨跑", "SPORT", 2L, 8, 9);
    mockMvc
        .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
        .andExpect(jsonPath("$.data.list", hasSize(1)));
    mockMvc
        .perform(
            post("/api/v1/reco/refresh")
                .header("Authorization", support.bearer(fan))
                .header("Idempotency-Key", UUID.randomUUID().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.ok").value(true));
    mockMvc
        .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
        .andExpect(jsonPath("$.data.list", hasSize(2)));
  }

  @Test
  void weightsMustSumToOne() throws Exception {
    UserAccount admin = support.admin();
    mockMvc
        .perform(
            put("/api/v1/admin/reco/config")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"weights\":{\"tag\":0.5,\"time\":0.2,\"geo\":0.1,\"credit\":0.1,\"hot\":0.1,\"cf\":0.1},"
                        + "\"recallSize\":300,\"cacheTtlSec\":600}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("1.00")));
    mockMvc
        .perform(
            put("/api/v1/admin/reco/config")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"weights\":{\"tag\":0.30,\"time\":0.18,\"geo\":0.15,\"credit\":0.13,\"hot\":0.12,\"cf\":0.12},"
                        + "\"recallSize\":120,\"cacheTtlSec\":120}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.weights.tag").value(0.30))
        .andExpect(jsonPath("$.data.recallSize").value(120));
    mockMvc
        .perform(get("/api/v1/admin/reco/config").header("Authorization", support.bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.weights.tag").value(0.30))
        .andExpect(jsonPath("$.data.cacheTtlSec").value(120));
    // A normal user may not read or change the weights, and anonymous callers are refused earlier.
    UserAccount fan = support.user("BAOSHAN", 100);
    mockMvc
        .perform(get("/api/v1/admin/reco/config").header("Authorization", support.bearer(fan)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300));
    mockMvc.perform(get("/api/v1/admin/reco/config")).andExpect(status().isUnauthorized());
  }

  @Test
  void invitesAreDedupedAndCounted() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long id = support.activity(host, "宝山夜跑", "SPORT", 2L, 8, 6);
    UserAccount a = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    UserAccount b = support.userWithTags("BAOSHAN", 2L, 5L, 6L);
    MvcResult first =
        mockMvc
            .perform(
                post("/api/v1/reco/invite")
                    .header("Authorization", support.bearer(host))
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"activityId\":" + id + ",\"userIds\":[" + a.getId() + "," + b.getId() + "]}"))
            .andExpect(status().isOk())
            .andReturn();
    Integer sent = JsonPath.read(first.getResponse().getContentAsString(), "$.data.sent");
    assertEquals(2, sent.intValue());
    // The same people are not invited twice for the same activity.
    MvcResult second =
        mockMvc
            .perform(
                post("/api/v1/reco/invite")
                    .header("Authorization", support.bearer(host))
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"activityId\":" + id + ",\"userIds\":[" + a.getId() + "]}"))
            .andExpect(status().isOk())
            .andReturn();
    assertEquals(0, ((Integer) JsonPath.read(second.getResponse().getContentAsString(), "$.data.sent")).intValue());
    // Someone who is not the publisher is refused.
    mockMvc
        .perform(
            post("/api/v1/reco/invite")
                .header("Authorization", support.bearer(a))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"activityId\":" + id + ",\"userIds\":[" + b.getId() + "]}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void candidatesAreVisibleToThePublisherOnly() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long id = support.activity(host, "宝山夜跑", "SPORT", 2L, 8, 6);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    mockMvc
        .perform(get("/api/v1/reco/candidates/" + id).header("Authorization", support.bearer(host)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.list", hasSize(1)))
        .andExpect(jsonPath("$.data.list[0].id").value(fan.getId().intValue()));
    mockMvc
        .perform(get("/api/v1/reco/candidates/" + id).header("Authorization", support.bearer(fan)))
        .andExpect(status().isForbidden());
  }

  @Test
  void scoreIsAWeightedMeanNotARawSum() {
    RecoViews.Factors allOnes = new RecoViews.Factors(1.0, 1.0, 1.0, 1.0, 1.0, 0.0);
    assertEquals(1.0, RecoScorer.weightedMean(allOnes, RecoWeights.DEFAULT), 1e-9);
    RecoViews.Factors allZeros = new RecoViews.Factors(0.0, 0.0, 0.0, 0.0, 0.0, 1.0);
    assertEquals(0.0, RecoScorer.weightedMean(allZeros, RecoWeights.DEFAULT), 1e-9);
  }
}
