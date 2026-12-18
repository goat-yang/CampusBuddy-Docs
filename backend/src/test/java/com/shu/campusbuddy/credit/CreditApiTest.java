package com.shu.campusbuddy.credit;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

/** Contract 29-30 and the admin credit path: the ledger is append-only and sums to the cache. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CreditApiTest {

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
  void creditRuleComesFromConfiguration() throws Exception {
    mockMvc
        .perform(get("/api/v1/credit/rule").header("Authorization", support.bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.init").value(100))
        .andExpect(jsonPath("$.data.complete").value(2))
        .andExpect(jsonPath("$.data.lateCancel").value(-5))
        .andExpect(jsonPath("$.data.noshow").value(-10))
        .andExpect(jsonPath("$.data.banPublishBelow").value(60))
        .andExpect(jsonPath("$.data.banEnrollBelow").value(40));
    // The rule is protected like every other business endpoint.
    mockMvc.perform(get("/api/v1/credit/rule")).andExpect(status().isUnauthorized());
  }

  @Test
  void adminCreditAppendsLedgerAndCacheEqualsTheLedgerSum() throws Exception {
    UserAccount bob = support.user(80);
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/credit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"delta\":-15,\"reason\":\"违规扣分\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value(0))
        .andExpect(jsonPath("$.data.ok").value(true));
    assertEquals(65, support.score(bob.getId()));
    assertEquals(65L, support.ledgerSum(bob.getId()));
    // Opening balance from the first append + the admin row.
    assertEquals(2, support.ledgerCount(bob.getId()));
    assertEquals("ADMIN", support.latestBizType(bob.getId()));
    assertEquals(1, support.adminLogCount("USER", "CREDIT"));
    mockMvc
        .perform(get("/api/v1/users/me/credit/logs").header("Authorization", support.bearer(bob)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(2))
        .andExpect(jsonPath("$.data.list[0].changeScore").value(-15))
        .andExpect(jsonPath("$.data.list[0].beforeScore").value(80))
        .andExpect(jsonPath("$.data.list[0].afterScore").value(65))
        .andExpect(jsonPath("$.data.list[0].bizType").value("ADMIN"))
        .andExpect(jsonPath("$.data.list[0].reason", containsString("违规扣分")))
        .andExpect(jsonPath("$.data.list[0].createTime", matchesPattern("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
        .andExpect(jsonPath("$.data.list[1].bizType").value("INIT"));
  }

  @Test
  void creditIsClampedButTheLedgerStillSumsToTheCache() throws Exception {
    UserAccount bob = support.user(5);
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/credit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"delta\":-50,\"reason\":\"严重违规\"}"))
        .andExpect(status().isOk());
    assertEquals(0, support.score(bob.getId()));
    assertEquals(0L, support.ledgerSum(bob.getId()));
    // The row records the effective change after clamping, not the requested -50.
    Integer change =
        jdbc.queryForObject(
            "select change_score from t_credit_record where user_id = ? and biz_type = 'ADMIN'",
            Integer.class,
            bob.getId());
    assertEquals(-5, change);
  }

  @Test
  void creditRequestRejectsUnknownFieldsAndShortReason() throws Exception {
    UserAccount bob = support.user(80);
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/credit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"delta\":5,\"reason\":\"测试加回\",\"note\":\"x\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("note")));
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/credit")
                .header("Authorization", support.bearer(admin))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"delta\":5,\"reason\":\"x\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("reason")));
  }

  @Test
  void aNormalUserIsForbiddenOnAdminRoutes() throws Exception {
    UserAccount bob = support.user(80);
    mockMvc
        .perform(get("/api/v1/admin/users").header("Authorization", support.bearer(bob)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300));
    mockMvc
        .perform(
            patch("/api/v1/admin/users/" + bob.getId() + "/status")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"NORMAL\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value(40300));
  }
}
