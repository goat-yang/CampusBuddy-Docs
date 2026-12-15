package com.shu.campusbuddy.reco;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.auth.JwtService;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.auth.UserTagRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * RL-03 / PF-02: with the cache backend down, GET /reco/for-you must still answer HTTP 200 with a
 * joinable heat list and degraded=true. The failing cache stands in for a stopped Redis.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(RecoDegradationTest.StoppedRedis.class)
class RecoDegradationTest {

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
  void feedStaysSuccessfulAndIsMarkedDegraded() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long id = support.activity(host, "宝山夜跑", "SPORT", 2L, 8, 6);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    var response =
        mockMvc
            .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.degraded").value(true))
            .andExpect(jsonPath("$.data.batchId").isNotEmpty())
            .andReturn();
    List<Integer> ids = JsonPath.read(response.getResponse().getContentAsString(), "$.data.list[*].id");
    assertFalse(ids.isEmpty(), "the heat fallback still returns joinable activities");
    assertTrue(ids.contains((int) id));
  }

  @Test
  void degradedFeedOmitsActivitiesTheUserAlreadyJoined() throws Exception {
    UserAccount host = support.user("BAOSHAN", 100);
    long joined = support.activity(host, "已报名的夜跑", "SPORT", 2L, 8, 6);
    long open = support.activity(host, "还没报名的夜跑", "SPORT", 2L, 8, 8);
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    support.enroll(fan, joined);
    var response =
        mockMvc
            .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.degraded").value(true))
            .andReturn();
    List<Integer> ids = JsonPath.read(response.getResponse().getContentAsString(), "$.data.list[*].id");
    assertFalse(ids.contains((int) joined));
    assertTrue(ids.contains((int) open));
  }

  @Test
  void degradedFeedIsEmptyOnlyWhenNothingIsJoinable() throws Exception {
    UserAccount fan = support.userWithTags("BAOSHAN", 2L, 3L, 4L);
    var response =
        mockMvc
            .perform(get("/api/v1/reco/for-you").param("scene", "home").header("Authorization", support.bearer(fan)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.degraded").value(true))
            .andReturn();
    List<Integer> ids = JsonPath.read(response.getResponse().getContentAsString(), "$.data.list[*].id");
    assertTrue(ids.isEmpty());
  }

  /** Every cache call fails, exactly like a Redis process that has been stopped. */
  @TestConfiguration
  static class StoppedRedis {

    @Bean
    @Primary
    RecoCache stoppedRecoCache() {
      return new RecoCache() {
        @Override
        public Optional<List<Long>> get(long userId) {
          throw new CacheFailure("redis down", new IllegalStateException("down"));
        }

        @Override
        public void put(long userId, List<Long> activityIds, int ttlSec) {
          throw new CacheFailure("redis down", new IllegalStateException("down"));
        }

        @Override
        public void clear(long userId) {
          throw new CacheFailure("redis down", new IllegalStateException("down"));
        }
      };
    }
  }
}
