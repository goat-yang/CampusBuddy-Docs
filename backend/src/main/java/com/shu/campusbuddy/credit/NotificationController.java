package com.shu.campusbuddy.credit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.IdempotencyService;
import com.shu.campusbuddy.common.Payloads;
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

/** Contracts 31-33: inbox, mark read and subscribe template ids. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

  private static final Set<String> READ_FIELDS = Set.of("readFlag");
  private static final Set<String> SUBSCRIBE_FIELDS = Set.of("templateIds");

  private final NotificationService notifications;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public NotificationController(
      NotificationService notifications, IdempotencyService idempotency, ObjectMapper mapper) {
    this.notifications = notifications;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @GetMapping
  public ResponseEntity<ApiResponse> list(
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        ApiResponse.ok(
            notifications.page(
                user.id(), CreditHttp.pageNum(pageNum), CreditHttp.pageSize(pageSize))));
  }

  @PatchMapping("/{id}/read")
  public ResponseEntity<JsonNode> read(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody(required = false) JsonNode body) {
    JsonNode payload = body == null ? mapper.createObjectNode() : body;
    Payloads.check(payload, Set.of(), READ_FIELDS, Set.of());
    CreditRequests.ReadFlag request = CreditHttp.bind(mapper, payload, CreditRequests.ReadFlag.class);
    if (request.readFlag != null && !request.readFlag) {
      throw ApiException.bad("readFlag", "readFlag 只能是 true");
    }
    long messageId = CreditHttp.id("id", id);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/notifications/" + messageId + "/read",
            payload,
            () -> ApiResponse.ok(new CreditViews.ReadFlag(notifications.read(user.id(), messageId)))));
  }

  @PostMapping("/subscribe")
  public ResponseEntity<JsonNode> subscribe(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
    Payloads.check(body, SUBSCRIBE_FIELDS, Set.of(), SUBSCRIBE_FIELDS);
    CreditRequests.Subscribe request = CreditHttp.bind(mapper, body, CreditRequests.Subscribe.class);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/notifications/subscribe",
            body,
            () -> {
              notifications.subscribe(user.id(), request.templateIds);
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
  }
}
