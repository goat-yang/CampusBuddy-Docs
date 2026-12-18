package com.shu.campusbuddy.credit;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

/** FR-M8: module B's publish path and module D's review path both call the sensitive word gate. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SensitiveWordTest {

  @Autowired MockMvc mockMvc;
  @Autowired UserRepository users;
  @Autowired JwtService jwt;
  @Autowired JdbcTemplate jdbc;
  @Autowired SensitiveWordGate gate;

  private CreditTestSupport support;
  private UserAccount admin;

  @BeforeEach
  void setUp() {
    CreditTestSupport.clearAll(jdbc);
    support = new CreditTestSupport(users, jwt, mockMvc, jdbc);
    admin = support.admin();
  }

  @Test
  void seededWordBlocksPublishing() throws Exception {
    UserAccount host = support.user(100);
    mockMvc
        .perform(
            post("/api/v1/activities")
                .header("Authorization", support.bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    CreditTestSupport.body(
                        "周末代考兼职", CreditTestSupport.at(5), CreditTestSupport.at(4), 2, 8, false)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.data.field").value("title"))
        .andExpect(jsonPath("$.message", containsString("敏感词")));
    // Nothing was persisted for the rejected publish.
    mockMvc
        .perform(
            get("/api/v1/activities")
                .header("Authorization", support.bearer(host)))
        .andExpect(jsonPath("$.data.total").value(0));
  }

  @Test
  void wordAddedToTheTableGoesLiveAfterTheCacheRefreshes() throws Exception {
    jdbc.update(
        "insert into t_sensitive_word (word, category) values (?, ?)", "测试违禁词", "TEST");
    gate.refresh();
    UserAccount host = support.user(100);
    mockMvc
        .perform(
            post("/api/v1/activities")
                .header("Authorization", support.bearer(host))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    CreditTestSupport.body(
                        "测试违禁词活动", CreditTestSupport.at(5), CreditTestSupport.at(4), 2, 8, false)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.message", containsString("敏感词")));
  }

  @Test
  void reviewContentIsGated() throws Exception {
    UserAccount host = support.user(100);
    UserAccount bob = support.user(90);
    long activityId =
        support.publish(host, "宝山夜跑", CreditTestSupport.at(5), CreditTestSupport.at(4), 8);
    support.approve(admin, activityId);
    support.enroll(bob, activityId);
    support.markReviewable(activityId, bob.getId());
    mockMvc
        .perform(
            post("/api/v1/reviews")
                .header("Authorization", support.bearer(bob))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"activityId\":" + activityId + ",\"score\":5,\"content\":\"这里可以代考\",\"tags\":[]}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value(40001))
        .andExpect(jsonPath("$.data.field").value("content"))
        .andExpect(jsonPath("$.message", containsString("敏感词")));
  }
}
