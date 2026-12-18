package com.shu.campusbuddy.credit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.auth.RequireRole;
import com.shu.campusbuddy.common.ApiException;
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
import org.springframework.web.bind.annotation.PutMapping;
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
  private final IsolatedAudit audits;
  private final SensitiveWordAdmin words;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public AdminController(
      AdminService admin,
      IsolatedAudit audits,
      SensitiveWordAdmin words,
      IdempotencyService idempotency,
      ObjectMapper mapper) {
    this.admin = admin;
    this.audits = audits;
    this.words = words;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @RequireRole({"ADMIN", "REVIEWER"})
  @GetMapping("/activities/pending")
  public ResponseEntity<ApiResponse> pending(
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    return CreditHttp.noStore(
        ApiResponse.ok(admin.pending(CreditHttp.pageNum(pageNum), CreditHttp.pageSize(pageSize))));
  }

  @RequireRole({"ADMIN", "REVIEWER"})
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

  @RequireRole({"ADMIN", "REVIEWER"})
  @PostMapping("/activities/audit-batch")
  public ResponseEntity<JsonNode> auditBatch(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body, HttpServletRequest request) {
    Payloads.check(body, Set.of("ids"), Set.of("ids", "action"), Set.of("ids"));
    if (body.get("ids") == null || !body.get("ids").isArray() || body.get("ids").isEmpty()) {
      throw ApiException.bad("ids", "ids 不能为空");
    }
    String action = body.hasNonNull("action") ? body.get("action").asText() : "PASS";
    if (!"PASS".equals(action)) {
      throw ApiException.bad("action", "批量只支持通过");
    }
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/activities/audit-batch",
            body,
            () -> {
              int passed = 0;
              int skipped = 0;
              for (JsonNode idNode : body.get("ids")) {
                try {
                  long activityId = idNode.isNumber() ? idNode.longValue() : CreditHttp.id("ids", idNode.asText());
                  audits.pass(user.id(), activityId, ip(request));
                  passed++;
                } catch (ApiException ex) {
                  skipped++;
                }
              }
              return ApiResponse.ok(java.util.Map.of("passed", passed, "skipped", skipped));
            }));
  }

  @RequireRole({"ADMIN", "REVIEWER"})
  @GetMapping("/sensitive-words")
  public ResponseEntity<ApiResponse> sensitiveWords() {
    return CreditHttp.noStore(ApiResponse.ok(words.list()));
  }

  @RequireRole({"ADMIN", "REVIEWER"})
  @PostMapping("/sensitive-words")
  public ResponseEntity<JsonNode> addSensitiveWord(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
    Payloads.check(body, Set.of("word"), Set.of("word"), Set.of("word"));
    CurrentUser user = AuthContext.require();
    String word = body.get("word").asText();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/sensitive-words",
            body,
            () -> ApiResponse.ok(words.add(word))));
  }

  @RequireRole({"ADMIN", "REVIEWER"})
  @PostMapping("/sensitive-words/{id}/disable")
  public ResponseEntity<JsonNode> disableSensitiveWord(
      @PathVariable String id, @RequestHeader("Idempotency-Key") String key) {
    long wordId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/sensitive-words/" + wordId + "/disable",
            mapper.createObjectNode(),
            () -> {
              words.disable(wordId);
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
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

  @RequireRole({"ADMIN", "REVIEWER"})
  @GetMapping("/reports")
  public ResponseEntity<ApiResponse> reports(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    return CreditHttp.noStore(
        ApiResponse.ok(
            admin.tickets(status, CreditHttp.pageNum(pageNum), CreditHttp.pageSize(pageSize))));
  }

  @RequireRole({"ADMIN", "REVIEWER"})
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

  @RequireRole({"ADMIN", "REVIEWER"})
  @GetMapping("/reports/summary")
  public ResponseEntity<ApiResponse> reportSummary() {
    return CreditHttp.noStore(ApiResponse.ok(admin.reportSummary()));
  }

  @RequireRole({"ADMIN", "REVIEWER"})
  @PostMapping("/reports/{id}/claim")
  public ResponseEntity<JsonNode> claimReport(
      @PathVariable String id, @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
    long reportId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/reports/" + reportId + "/claim",
            mapper.createObjectNode(),
            () -> {
              admin.claimReport(user.id(), reportId, ip(request));
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
  }

  @GetMapping("/appeals")
  public ResponseEntity<ApiResponse> appeals(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    return CreditHttp.noStore(
        ApiResponse.ok(admin.appeals(status, CreditHttp.pageNum(pageNum), CreditHttp.pageSize(pageSize))));
  }

  @PostMapping("/appeals/{id}")
  public ResponseEntity<JsonNode> decideAppeal(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body,
      HttpServletRequest request) {
    Payloads.check(body, Set.of("action", "result"), Set.of("action", "result"), Set.of("action", "result"));
    long appealId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    String action = body.get("action").asText();
    String result = body.get("result").asText();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/appeals/" + appealId,
            body,
            () -> {
              admin.decideAppeal(user.id(), appealId, action, result, ip(request));
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
  }

  @GetMapping("/settings")
  public ResponseEntity<ApiResponse> settings() {
    return CreditHttp.noStore(ApiResponse.ok(admin.opsSettings()));
  }

  @PutMapping("/settings")
  public ResponseEntity<JsonNode> saveSettings(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body, HttpServletRequest request) {
    Payloads.check(
        body,
        Set.of(),
        Set.of("dailyPublishLimit", "clubDailyPublishLimit", "banPublishBelow", "banEnrollBelow", "remindMinutes"),
        Set.of());
    CurrentUser user = AuthContext.require();
    java.util.Map<String, Integer> incoming = new java.util.LinkedHashMap<>();
    for (String name :
        java.util.List.of(
            "dailyPublishLimit", "clubDailyPublishLimit", "banPublishBelow", "banEnrollBelow", "remindMinutes")) {
      if (body.hasNonNull(name)) {
        incoming.put(name, body.get(name).asInt());
      }
    }
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/settings",
            body,
            () -> ApiResponse.ok(admin.saveOpsSettings(user.id(), incoming, ip(request)))));
  }

  @PatchMapping("/users/{id}/role")
  public ResponseEntity<JsonNode> role(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body,
      HttpServletRequest request) {
    Payloads.check(body, Set.of("role"), Set.of("role"), Set.of("role"));
    long userId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    String roleName = body.get("role").asText();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/admin/users/" + userId + "/role",
            body,
            () -> {
              admin.assignRole(user.id(), userId, roleName, ip(request));
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
  }

  private static String ip(HttpServletRequest request) {
    return request == null ? "-" : request.getRemoteAddr();
  }
}
