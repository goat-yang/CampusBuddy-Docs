package com.shu.campusbuddy.credit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** FR-M7 / RL-02 / RL-05: credit changes only arrive through module B's events, after commit. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CreditEventTest {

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
  void finishGivesPlusTwoForPresentAndMinusTenForAbsent() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(90);
    UserAccount carol = support.user(90);
    long activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.enroll(carol, activityId);
    support.finish(
        host,
        activityId,
        "[{\"userId\":" + bob.getId() + ",\"present\":true},{\"userId\":" + carol.getId()
            + ",\"present\":false}]");
    assertEquals(92, support.score(bob.getId()));
    assertEquals(80, support.score(carol.getId()));
    assertEquals(92L, support.ledgerSum(bob.getId()));
    assertEquals(80L, support.ledgerSum(carol.getId()));
    assertEquals("COMPLETE", support.latestBizType(bob.getId()));
    assertEquals("NOSHOW", support.latestBizType(carol.getId()));
  }

  @Test
  void unsettledAttendanceWritesNoLedgerRow() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(90);
    UserAccount carol = support.user(90);
    long activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.enroll(carol, activityId);
    // Bob is omitted from the attendance records on purpose: he stays UNSETTLED.
    support.finish(host, activityId, "[{\"userId\":" + carol.getId() + ",\"present\":true}]");
    assertEquals("UNSETTLED", support.signupStatus(activityId, bob.getId()));
    assertEquals(0, support.ledgerCount(bob.getId()));
    assertEquals(90, support.score(bob.getId()));
    assertEquals("DONE", support.signupStatus(activityId, carol.getId()));
    assertEquals(92, support.score(carol.getId()));
  }

  @Test
  void lateCancelCostsFive() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(90);
    long activityId =
        support.publish(host, "宝山夜跑", CreditTestSupport.at(1), CreditTestSupport.inMinutes(10), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.cancel(bob, activityId);
    assertEquals(85, support.score(bob.getId()));
    assertEquals(85L, support.ledgerSum(bob.getId()));
    assertEquals("LATE_CANCEL", support.latestBizType(bob.getId()));
  }

  @Test
  void enrollingDoesNotChangeCredit() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(90);
    long activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    assertEquals(0, support.ledgerCount(bob.getId()));
    assertEquals(90, support.score(bob.getId()));
    assertNull(support.latestBizType(bob.getId()));
  }

  @Test
  void earlyCancelDoesNotTouchCredit() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(90);
    long activityId = support.publish(host, "宝山夜跑", CreditTestSupport.at(10), CreditTestSupport.at(9), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.cancel(bob, activityId);
    assertEquals(0, support.ledgerCount(bob.getId()));
    assertEquals(90, support.score(bob.getId()));
    assertNull(support.latestBizType(bob.getId()));
  }
}
