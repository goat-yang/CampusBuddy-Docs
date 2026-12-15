package com.shu.campusbuddy.activity;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class EnrollApiTest {

  @Autowired MockMvc mockMvc;
  @Autowired UserRepository users;
  @Autowired JwtService jwt;
  @Autowired ActivityRepository activities;
  @Autowired SignupRepository signups;
  @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

  private ActivityTestSupport support;
  private UserAccount host;

  @BeforeEach
  void setUp() {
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
    support = new ActivityTestSupport(users, jwt);
    host = support.user(100);
  }

  @Test
  void enrollApprovesImmediatelyAndTakesASeat() throws Exception {
    long id = activity(3, 8, false);
    UserAccount bob = support.user(100);
    mockMvc.perform(post("/api/v1/activities/" + id + "/enroll")
            .header("Authorization", support.bearer(bob))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"applyMsg\":\"带上我\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.status").value("APPROVED"))
        .andExpect(jsonPath("$.data.remainCount").value(7));
    mockMvc.perform(get("/api/v1/activities/" + id).header("Authorization", support.bearer(bob)))
        .andExpect(jsonPath("$.data.enrollNum").value(1))
        .andExpect(jsonPath("$.data.myEnrollmentStatus").value("APPROVED"));
  }

  @Test
  void enrollingTwiceReturns40902() throws Exception {
    long id = activity(3, 8, false);
    UserAccount bob = support.user(100);
    enroll(bob, id).andExpect(status().isOk());
    enroll(bob, id)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40902))
        .andExpect(jsonPath("$.message", containsString("已报名")));
    assertEquals(1, signups.findByActivityIdOrderBySignupTimeAscIdAsc(id).size());
  }

  @Test
  void aFullActivityRefusesWithoutWaitlist() throws Exception {
    long id = activity(2, 2, false);
    Activity row = activities.findById(id).orElseThrow();
    row.setAllowWaitlist(false);
    activities.save(row);
    enroll(support.user(100), id).andExpect(status().isOk());
    enroll(support.user(100), id).andExpect(status().isOk());
    enroll(support.user(100), id)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40903))
        .andExpect(jsonPath("$.message", containsString("满员")));
  }

  @Test
  void waitlistPromotesTheEarliestWaiterOnCancel() throws Exception {
    long id = activity(2, 2, false);
    UserAccount bob = support.user(100);
    UserAccount carol = support.user(100);
    UserAccount dave = support.user(100);
    enroll(bob, id).andExpect(status().isOk());
    enroll(carol, id).andExpect(status().isOk());
    enroll(dave, id)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("WAITLIST"))
        .andExpect(jsonPath("$.data.remainCount").value(0));
    mockMvc.perform(delete("/api/v1/activities/" + id + "/enroll")
            .header("Authorization", support.bearer(bob))
            .header("Idempotency-Key", UUID.randomUUID().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.remainCount").value(0))
        .andExpect(jsonPath("$.data.promotedUserId").value(dave.getId().intValue()));
    Signup promoted = signups.findOne(id, dave.getId());
    assertEquals(ActivityVocabulary.APPROVED, promoted.getStatus());
  }

  @Test
  void aClashingStartTimeReturns40904() throws Exception {
    long first = activity(3, 8, false, ActivityTestSupport.at(10));
    // Thirty minutes later is inside the 60 minute clash window (FR-M4-03).
    long second = activity(3, 8, false, ActivityTestSupport.at(10, 30));
    UserAccount bob = support.user(100);
    enroll(bob, first).andExpect(status().isOk());
    enroll(bob, second)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40904))
        .andExpect(jsonPath("$.message", containsString("时间冲突")));
    // Exactly sixty minutes apart is allowed, since the rule is "less than 60 minutes".
    long third = activity(3, 8, false, ActivityTestSupport.at(11));
    enroll(bob, third).andExpect(status().isOk());
  }

  @Test
  void needConfirmKeepsTheEnrollmentWaitingForTheHost() throws Exception {
    long id = activity(3, 8, true);
    UserAccount bob = support.user(100);
    MvcResult result = enroll(bob, id)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("APPLYING"))
        .andExpect(jsonPath("$.data.remainCount").value(8))
        .andReturn();
    int enrollmentId = JsonPath.read(result.getResponse().getContentAsString(), "$.data.enrollmentId");
    // A stranger cannot see the roster.
    mockMvc.perform(get("/api/v1/activities/" + id + "/enrollments")
            .header("Authorization", support.bearer(bob)))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/api/v1/activities/" + id + "/enrollments")
            .header("Authorization", support.bearer(host)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.list[0].status").value("APPLYING"))
        .andExpect(jsonPath("$.data.list[0].user.id").value(bob.getId().intValue()));
    mockMvc.perform(post("/api/v1/enrollments/" + enrollmentId + "/audit")
            .header("Authorization", support.bearer(host))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"action\":\"APPROVE\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("APPROVED"));
    mockMvc.perform(get("/api/v1/activities/" + id).header("Authorization", support.bearer(host)))
        .andExpect(jsonPath("$.data.remainCount").value(7));
  }

  @Test
  void auditRejectsPeopleThatAreNotApplyingOrNotTheHost() throws Exception {
    long id = activity(3, 8, false);
    UserAccount bob = support.user(100);
    MvcResult result = enroll(bob, id).andExpect(status().isOk()).andReturn();
    int enrollmentId = JsonPath.read(result.getResponse().getContentAsString(), "$.data.enrollmentId");
    // The activity does not need confirmation, so a plain approval is not a legal transition.
    mockMvc.perform(post("/api/v1/enrollments/" + enrollmentId + "/audit")
            .header("Authorization", support.bearer(host))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"action\":\"APPROVE\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value(40901));
    UserAccount stranger = support.user(100);
    mockMvc.perform(post("/api/v1/enrollments/" + enrollmentId + "/audit")
            .header("Authorization", support.bearer(stranger))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"action\":\"REMOVE\"}"))
        .andExpect(status().isNotFound());
  }

  @Test
  void finishMarksOnlyThePeopleItNamesAndLeavesTheRestUnsettled() throws Exception {
    long id = activity(3, 8, false);
    UserAccount bob = support.user(100);
    UserAccount carol = support.user(100);
    enroll(bob, id).andExpect(status().isOk());
    enroll(carol, id).andExpect(status().isOk());
    Activity row = activities.findById(id).orElseThrow();
    row.setStatus(ActivityVocabulary.ONGOING);
    activities.save(row);
    String body =
        "{\"records\":[{\"userId\":"
            + bob.getId()
            + ",\"present\":true},{\"userId\":"
            + carol.getId()
            + ",\"present\":false}]}";
    mockMvc.perform(post("/api/v1/activities/" + id + "/finish")
            .header("Authorization", support.bearer(host))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.marked").value(2))
        .andExpect(jsonPath("$.data.unsettled").value(0));
    assertEquals(ActivityVocabulary.DONE, signups.findOne(id, bob.getId()).getStatus());
    assertEquals(ActivityVocabulary.NOSHOW, signups.findOne(id, carol.getId()).getStatus());
    assertEquals(ActivityVocabulary.FINISHED, activities.findById(id).orElseThrow().getStatus());
  }

  @Test
  void omittedAttendeesStayUnsettledInsteadOfCountingAsPresent() throws Exception {
    long id = activity(2, 4, false);
    UserAccount bob = support.user(100);
    UserAccount carol = support.user(100);
    enroll(bob, id).andExpect(status().isOk());
    enroll(carol, id).andExpect(status().isOk());
    Activity row = activities.findById(id).orElseThrow();
    row.setStatus(ActivityVocabulary.ONGOING);
    activities.save(row);
    mockMvc.perform(post("/api/v1/activities/" + id + "/finish")
            .header("Authorization", support.bearer(host))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"records\":[{\"userId\":" + bob.getId() + ",\"present\":true}]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.marked").value(1))
        .andExpect(jsonPath("$.data.unsettled").value(1));
    assertEquals(ActivityVocabulary.DONE, signups.findOne(id, bob.getId()).getStatus());
    // Not marked means no credit change at all (FR-M4-07), never "assume everyone came".
    assertEquals(ActivityVocabulary.UNSETTLED, signups.findOne(id, carol.getId()).getStatus());
  }

  @Test
  void aLowCreditScoreBlocksEnrolling() throws Exception {
    long id = activity(3, 8, false);
    UserAccount poor = support.user(39);
    enroll(poor, id)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("信用分")));
    assertEquals(0, signups.findByActivityIdOrderBySignupTimeAscIdAsc(id).size());
  }

  @Test
  void unboundCampusIdCannotEnroll() throws Exception {
    long id = activity(3, 8, false);
    UserAccount guest = support.unboundUser();
    enroll(guest, id)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("绑定学号")));
  }

  @Test
  void cancelSignAndFinishNeedABoundCampusId() throws Exception {
    long id = activity(3, 8, false);
    UserAccount guest = support.unboundUser();
    mockMvc.perform(delete("/api/v1/activities/" + id + "/enroll")
            .header("Authorization", support.bearer(guest))
            .header("Idempotency-Key", UUID.randomUUID().toString()))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("绑定学号")));
    mockMvc.perform(post("/api/v1/activities/" + id + "/sign")
            .header("Authorization", support.bearer(guest))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"token\":\"123456\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("绑定学号")));
    mockMvc.perform(post("/api/v1/activities/" + id + "/finish")
            .header("Authorization", support.bearer(guest))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"records\":[]}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300))
        .andExpect(jsonPath("$.message", containsString("绑定学号")));
  }

  @Test
  void oneSeatOneWinnerUnderConcurrency() throws Exception {
    long id = activity(2, 3, false);
    // Two of the three seats are already taken, so exactly one seat is left.
    enroll(support.user(100), id).andExpect(status().isOk());
    enroll(support.user(100), id).andExpect(status().isOk());
    int contenders = 20;
    List<UserAccount> people = new ArrayList<>();
    for (int i = 0; i < contenders; i++) {
      people.add(support.user(100));
    }
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(contenders);
    List<Callable<String>> tasks = new ArrayList<>();
    for (UserAccount person : people) {
      tasks.add(
          () -> {
            start.await();
            MvcResult result =
                mockMvc
                    .perform(
                        post("/api/v1/activities/" + id + "/enroll")
                            .header("Authorization", support.bearer(person))
                            .header("Idempotency-Key", UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"applyMsg\":\"抢\"}"))
                    .andReturn();
            assertEquals(200, result.getResponse().getStatus());
            return JsonPath.read(result.getResponse().getContentAsString(), "$.data.status");
          });
    }
    List<Future<String>> futures = new ArrayList<>();
    for (Callable<String> task : tasks) {
      futures.add(pool.submit(task));
    }
    start.countDown();
    int approved = 0;
    int waitlisted = 0;
    for (Future<String> future : futures) {
      String outcome = future.get();
      if (ActivityVocabulary.APPROVED.equals(outcome)) {
        approved++;
      } else {
        assertEquals(ActivityVocabulary.WAITLIST, outcome);
        waitlisted++;
      }
    }
    pool.shutdown();
    int seated = signups.countSeats(id, ActivityVocabulary.OCCUPYING);
    assertEquals(1, approved, "only one request may win the last seat");
    assertEquals(3, seated, "seats never exceed maxNum");
    assertEquals(contenders - 1, waitlisted, "the rest queue instead of taking a seat");
  }

  private org.springframework.test.web.servlet.ResultActions enroll(UserAccount user, long activityId)
      throws Exception {
    return mockMvc.perform(post("/api/v1/activities/" + activityId + "/enroll")
        .header("Authorization", support.bearer(user))
        .header("Idempotency-Key", UUID.randomUUID().toString())
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"applyMsg\":\"带上我\"}"));
  }

  private long activity(int minNum, int maxNum, boolean needConfirm) throws Exception {
    return activity(minNum, maxNum, needConfirm, ActivityTestSupport.at(10));
  }

  private long activity(int minNum, int maxNum, boolean needConfirm, String start) throws Exception {
    String body =
        ActivityTestSupport.body("宝山夜跑", start, ActivityTestSupport.at(1), minNum, maxNum, "PENDING", needConfirm);
    MvcResult result = mockMvc.perform(post("/api/v1/activities")
            .header("Authorization", support.bearer(host))
            .header("Idempotency-Key", UUID.randomUUID().toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isOk())
        .andReturn();
    long id = ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.data.id")).longValue();
    Activity row = activities.findById(id).orElseThrow();
    row.setStatus(ActivityVocabulary.SIGNUP);
    activities.save(row);
    return id;
  }
}
