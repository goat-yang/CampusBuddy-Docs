package com.shu.campusbuddy.activity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.auth.RequireCampusBound;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.IdempotencyService;
import com.shu.campusbuddy.common.Payloads;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contracts 16-21: enroll, cancel, roster, audit, sign-in and finish. */
@RestController
@RequestMapping("/api/v1")
public class EnrollController {

  private static final Set<String> ENROLL_FIELDS = Set.of("applyMsg");
  private static final Set<String> AUDIT_FIELDS = Set.of("action", "reason");
  private static final Set<String> SIGN_FIELDS = Set.of("token");
  private static final Set<String> FINISH_FIELDS = Set.of("records");

  private final EnrollService enrollments;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public EnrollController(EnrollService enrollments, IdempotencyService idempotency, ObjectMapper mapper) {
    this.enrollments = enrollments;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @PostMapping("/activities/{id}/enroll")
  @RequireCampusBound
  public ResponseEntity<JsonNode> enroll(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body) {
    Payloads.check(body, ENROLL_FIELDS, ENROLL_FIELDS, Set.of());
    ActivityRequests.Enroll request = bind(body, ActivityRequests.Enroll.class);
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/" + activityId + "/enroll",
            body,
            () -> ApiResponse.ok(enrollments.enroll(user.id(), activityId, request.applyMsg))));
  }

  @DeleteMapping("/activities/{id}/enroll")
  @RequireCampusBound
  public ResponseEntity<JsonNode> cancel(
      @PathVariable String id, @RequestHeader("Idempotency-Key") String key) {
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/" + activityId + "/enroll/cancel",
            mapper.createObjectNode(),
            () -> ApiResponse.ok(enrollments.cancel(user.id(), activityId))));
  }

  @GetMapping("/activities/{id}/enrollments")
  public ResponseEntity<ApiResponse> roster(
      @PathVariable String id,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.require();
    return noStore(
        ApiResponse.ok(
            enrollments.listEnrollments(
                user.id(),
                user.role(),
                HttpParams.id("id", id),
                HttpParams.pageNum(pageNum),
                HttpParams.pageSize(pageSize))));
  }

  @PostMapping("/enrollments/{id}/audit")
  public ResponseEntity<JsonNode> audit(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body) {
    Payloads.check(body, Set.of("action"), AUDIT_FIELDS, Set.of("action"));
    ActivityRequests.Audit request = bind(body, ActivityRequests.Audit.class);
    long enrollmentId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/enrollments/" + enrollmentId + "/audit",
            body,
            () -> ApiResponse.ok(enrollments.audit(user.id(), enrollmentId, request.action, request.reason))));
  }

  @PostMapping("/activities/{id}/sign")
  @RequireCampusBound
  public ResponseEntity<JsonNode> sign(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body) {
    Payloads.check(body, SIGN_FIELDS, SIGN_FIELDS, SIGN_FIELDS);
    ActivityRequests.Sign request = bind(body, ActivityRequests.Sign.class);
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/" + activityId + "/sign",
            body,
            () -> ApiResponse.ok(new ActivityViews.Signed(enrollments.sign(user.id(), activityId, request.token)))));
  }

  @PostMapping("/activities/{id}/finish")
  @RequireCampusBound
  public ResponseEntity<JsonNode> finish(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body) {
    Payloads.check(body, FINISH_FIELDS, FINISH_FIELDS, FINISH_FIELDS);
    ActivityRequests.Finish request = bind(body, ActivityRequests.Finish.class);
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/" + activityId + "/finish",
            body,
            () -> ApiResponse.ok(enrollments.finish(user.id(), activityId, request.records))));
  }

  private <T> T bind(JsonNode body, Class<T> type) {
    try {
      return mapper.convertValue(body, type);
    } catch (IllegalArgumentException ex) {
      throw ApiException.bad("body", "请求体无法解析");
    }
  }

  private static ResponseEntity<ApiResponse> noStore(ApiResponse body) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  private static ResponseEntity<JsonNode> noStore(ResponseEntity<JsonNode> body) {
    return ResponseEntity.status(body.getStatusCode()).cacheControl(CacheControl.noStore()).body(body.getBody());
  }
}
