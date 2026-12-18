package com.shu.campusbuddy.reco;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.IdempotencyService;
import com.shu.campusbuddy.common.Payloads;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contracts 22-28: the home feed, its explanations, similar activities and the event log. */
@RestController
@RequestMapping("/api/v1/reco")
public class RecoController {

  private static final Set<String> EVENT_FIELDS = Set.of("batchId", "activityId", "eventType", "position", "scene");
  private static final Set<String> INVITE_FIELDS = Set.of("activityId", "userIds");

  private final RecoService reco;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public RecoController(RecoService reco, IdempotencyService idempotency, ObjectMapper mapper) {
    this.reco = reco;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @GetMapping("/for-you")
  public ResponseEntity<ApiResponse> forYou(
      @RequestParam(required = false) String scene,
      @RequestParam(required = false) String campus,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.require();
    return noStore(
        ApiResponse.ok(
            reco.forYou(
                user.id(),
                scene,
                campus,
                RecoParams.pageNum(pageNum),
                RecoParams.pageSize(pageSize))));
  }

  @GetMapping("/reasons/{activityId}")
  public ResponseEntity<ApiResponse> reasons(@PathVariable String activityId) {
    CurrentUser user = AuthContext.require();
    return noStore(ApiResponse.ok(reco.reasons(user.id(), RecoParams.id("activityId", activityId))));
  }

  @GetMapping("/similar/{activityId}")
  public ResponseEntity<ApiResponse> similar(
      @PathVariable String activityId, @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.require();
    return noStore(
        ApiResponse.ok(
            reco.similar(
                user.id(), RecoParams.id("activityId", activityId), RecoParams.pageSize(pageSize))));
  }

  @GetMapping("/candidates/{activityId}")
  public ResponseEntity<ApiResponse> candidates(@PathVariable String activityId) {
    CurrentUser user = AuthContext.require();
    return noStore(ApiResponse.ok(reco.candidates(user.id(), RecoParams.id("activityId", activityId))));
  }

  @PostMapping("/invite")
  public ResponseEntity<JsonNode> invite(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
    Payloads.check(body, INVITE_FIELDS, INVITE_FIELDS, INVITE_FIELDS);
    RecoRequests.Invite request = bind(body, RecoRequests.Invite.class);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/reco/invite",
            body,
            () -> ApiResponse.ok(reco.invite(user.id(), request.activityId, request.userIds))));
  }

  @PostMapping("/event")
  public ResponseEntity<ApiResponse> event(@RequestBody JsonNode body) {
    Payloads.check(body, EVENT_FIELDS, EVENT_FIELDS, EVENT_FIELDS);
    RecoRequests.Event request = bind(body, RecoRequests.Event.class);
    CurrentUser user = AuthContext.find().orElse(null);
    reco.record(user == null ? 0L : user.id(), request);
    return noStore(ApiResponse.ok(new RecoViews.Ok(true)));
  }

  @PostMapping("/refresh")
  public ResponseEntity<JsonNode> refresh(@RequestHeader("Idempotency-Key") String key) {
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/reco/refresh",
            mapper.createObjectNode(),
            () -> {
              reco.refresh(user.id());
              return ApiResponse.ok(new RecoViews.Ok(true));
            }));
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
