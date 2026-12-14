package com.shu.campusbuddy.credit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.auth.RequireRole;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.IdempotencyService;
import com.shu.campusbuddy.common.Payloads;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contract 40-41 plus the admin audit log: activity audit, users, reports and logs. */
@RestController
@RequestMapping("/api/v1/admin")
@RequireRole("ADMIN")
public class AdminController {

  private static final Set<String> AUDIT_FIELDS = Set.of("action", "reason");
  private static final Set<String> STATUS_FIELDS = Set.of("status");
  private static final Set<String> CREDIT_FIELDS = Set.of("delta", "reason");
  private static final Set<String> REPORT_ACTION_FIELDS = Set.of("action", "result");

  private final AdminService admin;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public AdminController(AdminService admin, IdempotencyService idempotency, ObjectMapper mapper) {
    this.admin = admin;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @GetMapping("/activities/pending")
  public ResponseEntity<ApiResponse> pending(
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    return CreditHttp.noStore(
        ApiResponse.ok(admin.pending(CreditHttp.pageNum(pageNum), CreditHttp.pageSize(pageSize))));
  }

  @PostMapping("/activities/{id}/audit")
  public ResponseEntity<JsonNode> audit(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body,
      HttpServletRequest request) {
    Payloads.check(body, Set.of("action"), AUDIT_FIELDS, Set.of("action"));
    CreditRequests.AdminActivityAudit audit =
        CreditHttp.bind(mapper, body, CreditRequests.AdminActivityAudit.class);
    long activityId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/activities/" + activityId + "/audit",
            body,
            () ->
                ApiResponse.ok(
                    admin.audit(user.id(), activityId, audit.action, audit.reason, ip(request)))));
  }

  @GetMapping("/users")
  public ResponseEntity<ApiResponse> users(
      @RequestParam(required = false) String nickname,
      @RequestParam(required = false) String college,
      @RequestParam(required = false) String creditMin,
      @RequestParam(required = false) String creditMax,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    return CreditHttp.noStore(
        ApiResponse.ok(
            admin.users(
                nickname,
                college,
                CreditHttp.intQuery("creditMin", creditMin),
                CreditHttp.intQuery("creditMax", creditMax),
                CreditHttp.pageNum(pageNum),
                CreditHttp.pageSize(pageSize))));
  }

  @PatchMapping("/users/{id}/status")
  public ResponseEntity<JsonNode> status(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body,
      HttpServletRequest request) {
    Payloads.check(body, STATUS_FIELDS, Set.of(), STATUS_FIELDS);
    CreditRequests.AdminUserStatus status =
        CreditHttp.bind(mapper, body, CreditRequests.AdminUserStatus.class);
    long userId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/users/" + userId + "/status",
            body,
            () -> {
              admin.status(user.id(), userId, status.status, ip(request));
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
  }

  @PatchMapping("/users/{id}/credit")
  public ResponseEntity<JsonNode> credit(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body,
      HttpServletRequest request) {
    Payloads.check(body, CREDIT_FIELDS, Set.of(), CREDIT_FIELDS);
    CreditRequests.AdminCredit credit = CreditHttp.bind(mapper, body, CreditRequests.AdminCredit.class);
    long userId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/users/" + userId + "/credit",
            body,
            () -> {
              admin.credit(user.id(), userId, credit.delta, credit.reason, ip(request));
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
  }

  @GetMapping("/reports")
  public ResponseEntity<ApiResponse> reports(
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    return CreditHttp.noStore(
        ApiResponse.ok(admin.tickets(CreditHttp.pageNum(pageNum), CreditHttp.pageSize(pageSize))));
  }

  @PatchMapping("/reports/{id}")
  public ResponseEntity<JsonNode> handleReport(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body,
      HttpServletRequest request) {
    Payloads.check(body, REPORT_ACTION_FIELDS, Set.of(), REPORT_ACTION_FIELDS);
    CreditRequests.AdminReportAction action =
        CreditHttp.bind(mapper, body, CreditRequests.AdminReportAction.class);
    long reportId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/reports/" + reportId,
            body,
            () -> {
              admin.handleReport(user.id(), reportId, action.action, action.result, ip(request));
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
  }

  @GetMapping("/logs")
  public ResponseEntity<ApiResponse> logs(
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    return CreditHttp.noStore(
        ApiResponse.ok(admin.logs(CreditHttp.pageNum(pageNum), CreditHttp.pageSize(pageSize))));
  }

  private static String ip(HttpServletRequest request) {
    return request == null ? "-" : request.getRemoteAddr();
  }
}
