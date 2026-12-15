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

/** Contracts 8-13: publish, read, edit, takedown, search and the hot list. */
@RestController
@RequestMapping("/api/v1/activities")
public class ActivityController {

  private static final Set<String> WRITE_FIELDS =
      Set.of(
          "title",
          "type",
          "tagIds",
          "description",
          "campus",
          "place",
          "placeNote",
          "startTime",
          "endTime",
          "enrollDeadline",
          "minNum",
          "maxNum",
          "imageUrls",
          "needConfirm",
          "status");
  private static final Set<String> WRITE_REQUIRED =
      Set.of(
          "title",
          "type",
          "tagIds",
          "description",
          "campus",
          "place",
          "startTime",
          "endTime",
          "enrollDeadline",
          "maxNum",
          "imageUrls",
          "status");
  private static final Set<String> OFFLINE_FIELDS = Set.of("reason");

  private final ActivityService activities;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public ActivityController(ActivityService activities, IdempotencyService idempotency, ObjectMapper mapper) {
    this.activities = activities;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @PostMapping
  @RequireCampusBound
  public ResponseEntity<JsonNode> create(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
    Payloads.check(body, WRITE_REQUIRED, WRITE_FIELDS, WRITE_REQUIRED);
    ActivityRequests.Write request = bind(body, ActivityRequests.Write.class);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(), key, "/api/v1/activities", body, () -> ApiResponse.ok(activities.create(user.id(), request))));
  }

  @PutMapping("/{id}")
  @RequireCampusBound
  public ResponseEntity<JsonNode> update(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody JsonNode body) {
    Payloads.check(body, WRITE_REQUIRED, WRITE_FIELDS, WRITE_REQUIRED);
    ActivityRequests.Write request = bind(body, ActivityRequests.Write.class);
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/" + activityId,
            body,
            () -> ApiResponse.ok(activities.update(user.id(), activityId, request))));
  }

  @PatchMapping("/{id}/offline")
  @RequireCampusBound
  public ResponseEntity<JsonNode> offline(
      @PathVariable String id,
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody(required = false) JsonNode body) {
    JsonNode payload = body == null ? mapper.createObjectNode() : body;
    Payloads.check(payload, Set.of(), OFFLINE_FIELDS, Set.of());
    ActivityRequests.Offline request = bind(payload, ActivityRequests.Offline.class);
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/" + activityId + "/offline",
            payload,
            () -> ApiResponse.ok(activities.offline(user.id(), user.role(), activityId, request.reason))));
  }

  @GetMapping
  public ResponseEntity<ApiResponse> list(
      @RequestParam(required = false) String type,
      @RequestParam(required = false) String tag,
      @RequestParam(required = false) String campus,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String timeRange,
      @RequestParam(required = false) String startFrom,
      @RequestParam(required = false) String startTo,
      @RequestParam(required = false) Integer minCredit,
      @RequestParam(required = false) String sort,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.require();
    ActivityService.ListQuery query =
        new ActivityService.ListQuery(
            type,
            tag,
            campus,
            keyword,
            timeRange,
            startFrom,
            startTo,
            minCredit,
            sort,
            HttpParams.pageNum(pageNum),
            HttpParams.pageSize(pageSize));
    return noStore(ApiResponse.ok(activities.list(query, user.id())));
  }

  @GetMapping("/hot")
  public ResponseEntity<ApiResponse> hot(@RequestParam(required = false) String pageSize) {
    AuthContext.require();
    return noStore(ApiResponse.ok(activities.hot(HttpParams.pageSize(pageSize))));
  }

  @GetMapping("/{id}")
  public ResponseEntity<ApiResponse> detail(@PathVariable String id) {
    CurrentUser user = AuthContext.require();
    return noStore(ApiResponse.ok(activities.detail(user.id(), user.role(), HttpParams.id("id", id))));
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
