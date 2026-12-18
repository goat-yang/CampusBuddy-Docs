package com.shu.campusbuddy.reco;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.auth.RequireRole;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.IdempotencyService;
import com.shu.campusbuddy.common.Payloads;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The recommendation weights are implemented by module C but exposed under /admin (contract 41).
 * The write is restricted to the ADMIN role taken from the JWT, not from the body.
 */
@RestController
@RequestMapping("/api/v1/admin/reco")
@RequireRole("ADMIN")
public class RecoAdminController {

  private static final Set<String> CONFIG_FIELDS = Set.of("weights", "recallSize", "cacheTtlSec");

  private final RecoService reco;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public RecoAdminController(RecoService reco, IdempotencyService idempotency, ObjectMapper mapper) {
    this.reco = reco;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @GetMapping("/config")
  public ResponseEntity<ApiResponse> get() {
    AuthContext.require();
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(reco.getConfig()));
  }

  @PutMapping("/config")
  public ResponseEntity<JsonNode> put(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
    Payloads.check(body, Set.of("weights"), CONFIG_FIELDS, Set.of("weights"));
    RecoRequests.Config request = bind(body);
    CurrentUser user = AuthContext.require();
    return ResponseEntity.status(200)
        .cacheControl(CacheControl.noStore())
        .body(
            idempotency
                .execute(
                    user.id(),
                    key,
                    "/api/v1/admin/reco/config",
                    body,
                    () -> ApiResponse.ok(reco.putConfig(user.id(), request)))
                .getBody());
  }

  private RecoRequests.Config bind(JsonNode body) {
    try {
      return mapper.convertValue(body, RecoRequests.Config.class);
    } catch (IllegalArgumentException ex) {
      // A weight record whose constructor rejected the value must keep its own 40001 message;
      // Jackson wraps it, so the original ApiException is unwrapped here.
      for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
        if (cause instanceof ApiException api) {
          throw api;
        }
      }
      throw ApiException.bad("body", "请求体无法解析");
    }
  }
}
