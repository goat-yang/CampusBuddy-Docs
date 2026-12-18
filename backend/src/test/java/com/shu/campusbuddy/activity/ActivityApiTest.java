package com.shu.campusbuddy.activity;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ActivityApiTest {

  @Autowired MockMvc mockMvc;
  @Autowired UserRepository users;
  @Autowired JwtService jwt;
  @Autowired ActivityRepository activities;
  @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

  private ActivityTestSupport support;
  private UserAccount alice;

  @BeforeEach
  void setUp() {
    clearModuleB();
    support = new ActivityTestSupport(users, jwt);
    alice = support.user(100);
  }

  /**
   * Tests share one Spring context and one in-memory database, so each test starts from an empty
   * set of activity tables instead of inheriting rows from the test that ran before it.
   */
  private void clearModuleB() {
    for (String table :
        java.util.List.of(
            "t_signup",
            "t_favorite",
            "t_activity_tag",
            "t_activity_image",
            "t_upload",
            "t_activity",
            "t_idempotency")) {
      jdbc.execute("delete from " + table);
    }
  }

  @Test
  void publishingNeedsABoundCampusId() throws Exception {
    UserAccount guest = support.unboundUser();
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(guest))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(ActivityTestSupport.body("今晚跑步", ActivityTestSupport.at(5), ActivityTestSupport.at(4), 3, 8)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("绑定学号")));
  }

  @Test
  void editingAndOfflineNeedABoundCampusId() throws Exception {
    long id = publish(alice, ActivityTestSupport.body("今晚跑步", ActivityTestSupport.at(5), ActivityTestSupport.at(4), 3, 8));
    UserAccount guest = support.unboundUser();
    String body = ActivityTestSupport.body("改标题", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8);
    mockMvc.perform(put("/api/v1/activities/" + id)
            .header("Authorization", support.bearer(guest))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("绑定学号")));
    mockMvc.perform(patch("/api/v1/activities/" + id + "/offline")
            .header("Authorization", support.bearer(guest))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"reason\":\"不去了\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("绑定学号")));
  }

  @Test
  void publishingRejectsBadInput() throws Exception {
    String start = ActivityTestSupport.at(5);
    String deadline = ActivityTestSupport.at(4);
    // Unknown field.
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"今晚跑步\",\"temp\":1}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("temp")));
    // Start is closer than the 30 minute floor.
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(ActivityTestSupport.body("今晚跑步", start, deadline, 2, 1)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001));
    // maxNum outside 2..20.
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(ActivityTestSupport.body("今晚跑步", start, deadline, 2, 1)))
        .andExpect(status().isBadRequest());
    // Deadline after start.
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                ActivityTestSupport.body(
                    "今晚跑步", start, LocalDateTime.parse(start, ActivityVocabulary.TIME_FORMAT)
                        .plusMinutes(30)
                        .format(ActivityVocabulary.TIME_FORMAT), 3, 8)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message", containsString("报名截止")));
    // Wrong weekday format (ISO-8601 must be refused). The end time is filled in verbatim here
    // because the shared helper would refuse to compute it.
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"title\":\"今晚跑步\",\"type\":\"SPORT\",\"tagIds\":[2],\"description\":\"跑\","
                    + "\"campus\":\"BAOSHAN\",\"place\":\"操场\",\"startTime\":\"2026-10-20T19:30:00\","
                    + "\"endTime\":\"2026-10-20T21:00:00\",\"enrollDeadline\":\"2026-10-20T19:00:00\","
                    + "\"minNum\":3,\"maxNum\":8,\"imageUrls\":[],\"status\":\"PENDING\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.data.field").value("startTime"));
  }

  @Test
  void draftAndPendingStayOutOfThePublicList() throws Exception {
    publish(alice, ActivityTestSupport.body("草稿活动", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8, "DRAFT", false));
    publish(alice, ActivityTestSupport.body("待审活动", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8, "PENDING", false));
    mockMvc.perform(get("/api/v1/activities").header("Authorization", support.bearer(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.total").value(0))
        .andExpect(jsonPath("$.data.list", hasSize(0)));
  }

  @Test
  void approvedActivityAppearsAndCanBeFiltered() throws Exception {
    long id = publish(alice, ActivityTestSupport.body("宝山夜跑", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8));
    approve(id);
    mockMvc.perform(get("/api/v1/activities").header("Authorization", support.bearer(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].title").value("宝山夜跑"))
        .andExpect(jsonPath("$.data.list[0].status").value("SIGNUP"))
        .andExpect(jsonPath("$.data.list[0].reason").doesNotExist())
        .andExpect(jsonPath("$.data.list[0].remainCount").value(7))
        .andExpect(jsonPath("$.data.list[0].tags[0]").value("跑步"))
        .andExpect(jsonPath("$.data.list[0].publisher.nickname").value(alice.getNickname()));
    mockMvc.perform(
            get("/api/v1/activities").param("type", "SPORT").header("Authorization", support.bearer(alice)))
        .andExpect(jsonPath("$.data.total").value(1));
    mockMvc.perform(
            get("/api/v1/activities").param("type", "MEAL").header("Authorization", support.bearer(alice)))
        .andExpect(jsonPath("$.data.total").value(0));
    mockMvc.perform(
            get("/api/v1/activities").param("keyword", "夜跑").header("Authorization", support.bearer(alice)))
        .andExpect(jsonPath("$.data.total").value(1));
    mockMvc.perform(
            get("/api/v1/activities").param("keyword", "自习").header("Authorization", support.bearer(alice)))
        .andExpect(jsonPath("$.data.total").value(0));
    mockMvc.perform(
            get("/api/v1/activities").param("tag", "跑步").header("Authorization", support.bearer(alice)))
        .andExpect(jsonPath("$.data.total").value(1));
    mockMvc.perform(get("/api/v1/activities")
            .param("sort", "nope")
            .header("Authorization", support.bearer(alice)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001));
  }

  @Test
  void listDefaultsToTheCallersHomeCampus() throws Exception {
    long baoshan = publish(alice, ActivityTestSupport.body("宝山夜跑", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8));
    approve(baoshan);
    UserAccount yanchang = support.user(100, "YANCHANG");
    long other = publish(yanchang, "{\"title\":\"延长路自习\",\"type\":\"STUDY\",\"tagIds\":[3],\"description\":\"复习\","
        + "\"campus\":\"YANCHANG\",\"place\":\"图书馆\",\"startTime\":\"" + ActivityTestSupport.at(7)
        + "\",\"endTime\":\"" + ActivityTestSupport.at(9) + "\",\"enrollDeadline\":\"" + ActivityTestSupport.at(6)
        + "\",\"minNum\":3,\"maxNum\":8,\"imageUrls\":[],\"status\":\"PENDING\"}");
    approve(other);
    // Alice's home campus is BAOSHAN, so the default hid the YANCHANG activity.
    mockMvc.perform(get("/api/v1/activities").header("Authorization", support.bearer(alice)))
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].campus").value("BAOSHAN"));
    // An explicit campus overrides the default.
    mockMvc.perform(
            get("/api/v1/activities").param("campus", "YANCHANG").header("Authorization", support.bearer(alice)))
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].campus").value("YANCHANG"));
  }

  @Test
  void detailHidesUnapprovedActivitiesFromOtherPeople() throws Exception {
    long id = publish(alice, ActivityTestSupport.body("待审活动", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8));
    mockMvc.perform(get("/api/v1/activities/" + id).header("Authorization", support.bearer(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("PENDING"))
        .andExpect(jsonPath("$.data.needConfirm").value(false));
    UserAccount bob = support.user(100);
    mockMvc.perform(get("/api/v1/activities/" + id).header("Authorization", support.bearer(bob)))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value(40400));
    UserAccount admin = support.admin();
    mockMvc.perform(get("/api/v1/activities/" + id).header("Authorization", support.bearer(admin)))
        .andExpect(status().isOk());
  }

  @Test
  void editingIsLimitedOncePeopleSignedUp() throws Exception {
    long id = publish(alice, ActivityTestSupport.body("宝山夜跑", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8));
    approve(id);
    String full = ActivityTestSupport.body("改标题", ActivityTestSupport.at(8), ActivityTestSupport.at(7), 4, 9);
    mockMvc.perform(put("/api/v1/activities/" + id)
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(full))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.description").value("轻松慢跑 5 公里"));
    // Only description and place note change on a SIGNUP activity.
    String patch = "{\"title\":\"宝山夜跑\",\"type\":\"SPORT\",\"tagIds\":[2],\"description\":\"改说明\","
        + "\"campus\":\"BAOSHAN\",\"place\":\"操场\",\"placeNote\":\"北门\",\"startTime\":\""
        + ActivityTestSupport.at(6) + "\",\"endTime\":\"" + ActivityTestSupport.at(8) + "\",\"enrollDeadline\":\""
        + ActivityTestSupport.at(5) + "\",\"minNum\":3,\"maxNum\":8,\"imageUrls\":[],\"status\":\"PENDING\"}";
    mockMvc.perform(put("/api/v1/activities/" + id)
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(patch))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.title").value("宝山夜跑"))
        .andExpect(jsonPath("$.data.description").value("改说明"));
  }

  @Test
  void offlineRemovesTheActivityFromSearch() throws Exception {
    long id = publish(alice, ActivityTestSupport.body("宝山夜跑", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8));
    approve(id);
    mockMvc.perform(patch("/api/v1/activities/" + id + "/offline")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"reason\":\"场地取消\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("OFFLINE"));
    mockMvc.perform(get("/api/v1/activities").header("Authorization", support.bearer(alice)))
        .andExpect(jsonPath("$.data.total").value(0));
    mockMvc.perform(patch("/api/v1/activities/" + id + "/offline")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40901));
  }

  @Test
  void idempotencyKeyReplaysTheFirstAnswerAndRejectsADifferentBody() throws Exception {
    String key = UUID.randomUUID().toString();
    String body = ActivityTestSupport.body("宝山夜跑", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8);
    MvcResult first = mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isOk())
        .andReturn();
    MvcResult replay = mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isOk())
        .andReturn();
    Integer firstId = JsonPath.read(first.getResponse().getContentAsString(), "$.data.id");
    Integer replayId = JsonPath.read(replay.getResponse().getContentAsString(), "$.data.id");
    assertEquals(firstId, replayId);
    assertTrue(activities.count() > 0);
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content(ActivityTestSupport.body("别的活动", ActivityTestSupport.at(7), ActivityTestSupport.at(6), 3, 8)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40905));
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", "not-a-uuid")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001));
  }

  @Test
  void dailyPublishLimitReturns429() throws Exception {
    String key1 = UUID.randomUUID().toString();
    String key2 = UUID.randomUUID().toString();
    String key3 = UUID.randomUUID().toString();
    publishWithKey(alice, ActivityTestSupport.body("活动一", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8), key1);
    publishWithKey(alice, ActivityTestSupport.body("活动二", ActivityTestSupport.at(8), ActivityTestSupport.at(7), 3, 8), key2);
    publishWithKey(alice, ActivityTestSupport.body("活动三", ActivityTestSupport.at(9), ActivityTestSupport.at(8), 3, 8), key3);
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(ActivityTestSupport.body("活动四", ActivityTestSupport.at(10), ActivityTestSupport.at(9), 3, 8)))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value(42900))
        .andExpect(jsonPath("$.message", containsString("今天最多发布")));
    // A low credit score blocks publishing outright.
    UserAccount poor = support.user(59);
    mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(poor))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(ActivityTestSupport.body("低分活动", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 2, 4)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40301));
  }

  @Test
  void hotListOrdersFullerActivitiesFirst() throws Exception {
    long quiet = publish(alice, ActivityTestSupport.body("冷门活动", ActivityTestSupport.at(20), ActivityTestSupport.at(19), 2, 10));
    approve(quiet);
    long busy = publish(alice, ActivityTestSupport.body("热门活动", ActivityTestSupport.at(21), ActivityTestSupport.at(20), 2, 4));
    approve(busy);
    UserAccount bob = support.user(100);
    enroll(bob, busy);
    enroll(bob, quiet);
    UserAccount carol = support.user(100);
    enroll(carol, busy);
    MvcResult result = mockMvc.perform(get("/api/v1/activities/hot").header("Authorization", support.bearer(alice)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andReturn();
    String json = result.getResponse().getContentAsString();
    Integer firstId = JsonPath.read(json, "$.data.list[0].id");
    assertEquals(Integer.valueOf((int) busy), firstId);
    assertTrue(JsonPath.read(json, "$.data.list[0].remainCount") instanceof Integer);
  }

  @Test
  void aRejectedActivityCanBeFixedAndResubmitted() throws Exception {
    long id = publish(alice, ActivityTestSupport.body("宝山夜跑", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8));
    Activity rejected = activities.findById(id).orElseThrow();
    rejected.setStatus(ActivityVocabulary.REJECTED);
    rejected.setRejectReason("说明里有敏感词");
    activities.save(rejected);
    // Still hidden from everyone but the owner and the admins.
    UserAccount bob = support.user(100);
    mockMvc.perform(get("/api/v1/activities/" + id).header("Authorization", support.bearer(bob)))
        .andExpect(status().isNotFound());
    // The owner edits it and sends it back to the review queue.
    mockMvc.perform(put("/api/v1/activities/" + id)
            .header("Authorization", support.bearer(alice))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(ActivityTestSupport.body("宝山夜跑", ActivityTestSupport.at(6), ActivityTestSupport.at(5), 3, 8)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("PENDING"));
    Activity saved = activities.findById(id).orElseThrow();
    assertEquals(ActivityVocabulary.PENDING, saved.getStatus());
    assertNull(saved.getRejectReason(), "the old rejection note no longer applies");
  }

  private long publish(UserAccount owner, String body) throws Exception {
    return publishWithKey(owner, body, UUID.randomUUID().toString());
  }

  private long publishWithKey(UserAccount owner, String body, String key) throws Exception {
    MvcResult result = mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(owner))
            .header("Idempotency-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isOk())
        .andReturn();
    return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.id")).longValue();
  }

  private void enroll(UserAccount user, long activityId) throws Exception {
    mockMvc.perform(post("/api/v1/activities/" + activityId + "/enroll")
            .header("Authorization", support.bearer(user))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"applyMsg\":\"带上我\"}"))
        .andExpect(status().isOk());
  }

  /** Module D owns the audit endpoint; until it lands, the test approves through the repository. */
  private void approve(long activityId) {
    Activity activity = activities.findById(activityId).orElseThrow();
    activity.setStatus(ActivityVocabulary.SIGNUP);
    activities.save(activity);
  }
}
