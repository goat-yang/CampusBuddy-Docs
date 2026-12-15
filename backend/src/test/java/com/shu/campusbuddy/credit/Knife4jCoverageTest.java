package com.shu.campusbuddy.credit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** D4: Knife4j is listed but off by default; when enabled it must cover every D contract path. */
@SpringBootTest(
    properties = {
      "springdoc.api-docs.enabled=true",
      "springdoc.swagger-ui.enabled=true",
      "knife4j.enable=true"
    })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Knife4jCoverageTest {

  private static final List<String> D_PATHS =
      List.of(
          "/api/v1/users/me/credit/logs",
          "/api/v1/credit/rule",
          "/api/v1/notifications",
          "/api/v1/notifications/{id}/read",
          "/api/v1/notifications/subscribe",
          "/api/v1/reviews",
          "/api/v1/activities/{id}/reviews",
          "/api/v1/reports",
          "/api/v1/reports/{id}",
          "/api/v1/admin/activities/pending",
          "/api/v1/admin/activities/{id}/audit",
          "/api/v1/admin/users",
          "/api/v1/admin/users/{id}/status",
          "/api/v1/admin/users/{id}/credit",
          "/api/v1/admin/reports",
          "/api/v1/admin/reports/{id}",
          "/api/v1/admin/stats/overview",
          "/api/v1/admin/stats/activity-type",
          "/api/v1/admin/stats/credit-distribution",
          "/api/v1/admin/logs");

  @Autowired MockMvc mockMvc;

  @Test
  void generatedDocsCoverEveryDContractPath() throws Exception {
    MvcResult result =
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn();
    JsonNode paths =
        new ObjectMapper()
            .readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
            .path("paths");
    List<String> missing = D_PATHS.stream().filter(path -> !paths.has(path)).toList();
    assertTrue(missing.isEmpty(), "Knife4j/OpenAPI is missing D paths: " + missing);
  }

  @Test
  void knife4jPageIsServedWhenEnabled() throws Exception {
    mockMvc.perform(get("/doc.html")).andExpect(status().isOk());
  }
}
