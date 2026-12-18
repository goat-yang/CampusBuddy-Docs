package com.shu.campusbuddy.credit;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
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

/** FR-M6: station messages are created after commit, owner-scoped and counted once. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationApiTest {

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
  void cancelNotifiesThePublisherAndReadClearsTheBadge() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(100);
    long activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(10), CreditTestSupport.at(9), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.cancel(bob, activityId);

    MvcResult inbox = support.fetch(host, "/api/v1/notifications");
    assertEquals(1L, CreditTestSupport.number(inbox, "$.data.total"));
    assertEquals(1L, CreditTestSupport.number(inbox, "$.data.unreadCount"));
    assertEquals("ENROLL_CANCELED", CreditTestSupport.text(inbox, "$.data.list[0].type"));
    assertEquals("有人取消报名", CreditTestSupport.text(inbox, "$.data.list[0].title"));
    assertEquals(activityId, CreditTestSupport.number(inbox, "$.data.list[0].bizId"));
    long messageId = CreditTestSupport.number(inbox, "$.data.list[0].id");
    // The cancelling user does not get the publisher's inbox message.
    assertEquals(0L, CreditTestSupport.number(support.fetch(bob, "/api/v1/notifications"), "$.data.total"));

    mockMvc
        .perform(
            patch("/api/v1/notifications/" + messageId + "/read")
                .header("Authorization", support.bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"readFlag\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.readFlag").value(true));
    MvcResult after = support.fetch(host, "/api/v1/notifications");
    assertEquals(0L, CreditTestSupport.number(after, "$.data.unreadCount"));
    assertEquals(1L, CreditTestSupport.number(after, "$.data.total"));
    assertEquals(true, com.jayway.jsonpath.JsonPath.read(after.getResponse().getContentAsString(), "$.data.list[0].readFlag"));
    // OpenAPI declares no request body for this PATCH; sending none must still mark it read.
    mockMvc
        .perform(
            patch("/api/v1/notifications/" + messageId + "/read")
                .header("Authorization", support.bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.readFlag").value(true));
  }

  @Test
  void anotherUsersMessageAnswers40400() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(100);
    long activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(10), CreditTestSupport.at(9), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.cancel(bob, activityId);
    long messageId =
        CreditTestSupport.number(support.fetch(host, "/api/v1/notifications"), "$.data.list[0].id");
    mockMvc
        .perform(
            patch("/api/v1/notifications/" + messageId + "/read")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"readFlag\":true}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value(40400));
    mockMvc
        .perform(
            patch("/api/v1/notifications/" + messageId + "/read")
                .header("Authorization", support.bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"readFlag\":false}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001));
  }

  @Test
  void enrollmentAuditNotifiesBothOutcomes() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(100);
    UserAccount carol = support.user(100);
    long activityId =
        support.publishConfirming(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    long bobEnrollment = support.enroll(bob, activityId);
    long carolEnrollment = support.enroll(carol, activityId);
    support.auditEnrollment(host, bobEnrollment, "APPROVE");
    support.auditEnrollment(host, carolEnrollment, "REJECT");

    MvcResult bobInbox = support.fetch(bob, "/api/v1/notifications");
    assertEquals("ENROLL_APPROVED", CreditTestSupport.text(bobInbox, "$.data.list[0].type"));
    assertEquals(1L, CreditTestSupport.number(bobInbox, "$.data.unreadCount"));
    MvcResult carolInbox = support.fetch(carol, "/api/v1/notifications");
    assertEquals("ENROLL_REJECTED", CreditTestSupport.text(carolInbox, "$.data.list[0].type"));
    assertEquals(1L, CreditTestSupport.number(carolInbox, "$.data.unreadCount"));
  }

  @Test
  void offlineNotifiesEveryoneHoldingASeat() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(100);
    UserAccount carol = support.user(100);
    UserAccount dave = support.user(100);
    long activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.enroll(carol, activityId);
    support.offline(host, activityId);

    assertEquals("ACTIVITY_OFFLINE", CreditTestSupport.text(support.fetch(bob, "/api/v1/notifications"), "$.data.list[0].type"));
    assertEquals("ACTIVITY_OFFLINE", CreditTestSupport.text(support.fetch(carol, "/api/v1/notifications"), "$.data.list[0].type"));
    assertEquals(0, support.messageCount(dave.getId()));
    assertEquals(0, support.messageCount(host.getId()));
  }

  @Test
  void recoInviteBecomesAStationMessageForEachInvitee() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(100);
    long activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    mockMvc
        .perform(
            post("/api/v1/reco/invite")
                .header("Authorization", support.bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"activityId\":" + activityId + ",\"userIds\":[" + bob.getId() + "]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.sent").value(1));

    MvcResult inbox = support.fetch(bob, "/api/v1/notifications");
    assertEquals(1L, CreditTestSupport.number(inbox, "$.data.total"));
    assertEquals(1L, CreditTestSupport.number(inbox, "$.data.unreadCount"));
    assertEquals("ACTIVITY_INVITE", CreditTestSupport.text(inbox, "$.data.list[0].type"));
    assertEquals("收到活动邀请", CreditTestSupport.text(inbox, "$.data.list[0].title"));
    assertEquals(activityId, CreditTestSupport.number(inbox, "$.data.list[0].bizId"));
    assertEquals(0, support.messageCount(host.getId()));
  }

  @Test
  void subscribeStoresTemplateIdsAndRejectsNullEntries() throws Exception {
    UserAccount bob = support.user(100);
    mockMvc
        .perform(
            post("/api/v1/notifications/subscribe")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"templateIds\":[\"tpl-a\",\"tpl-b\"]}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.ok").value(true));
    String stored =
        jdbc.queryForObject(
            "select template_ids from t_subscribe_log where user_id = ?", String.class, bob.getId());
    assertEquals("tpl-a,tpl-b", stored);
    mockMvc
        .perform(
            post("/api/v1/notifications/subscribe")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"templateIds\":[null]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("templateIds")));
  }
}
