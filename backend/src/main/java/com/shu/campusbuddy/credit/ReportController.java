package com.shu.campusbuddy.credit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.IdempotencyService;
import com.shu.campusbuddy.common.Payloads;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Contracts 38-39: create a report ticket and read one's own ticket. */
@RestController
@RequestMapping("/api/v1")
public class ReportController {

  private static final Set<String> REPORT_REQUIRED =
      Set.of("targetType", "targetId", "reasonType", "content", "evidenceUrls");

  private final ReportService reports;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public ReportController(
      ReportService reports, IdempotencyService idempotency, ObjectMapper mapper) {
    this.reports = reports;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @PostMapping("/reports")
  public ResponseEntity<JsonNode> create(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
    Payloads.check(body, REPORT_REQUIRED, Set.of(), REPORT_REQUIRED);
    CreditRequests.ReportCreate request =
        CreditHttp.bind(mapper, body, CreditRequests.ReportCreate.class);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/reports",
            body,
            () -> ApiResponse.ok(reports.create(user.id(), request))));
  }

  @GetMapping("/reports/{id}")
  public ResponseEntity<ApiResponse> mine(@PathVariable String id) {
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(ApiResponse.ok(reports.mine(user.id(), CreditHttp.id("id", id))));
  }
}
