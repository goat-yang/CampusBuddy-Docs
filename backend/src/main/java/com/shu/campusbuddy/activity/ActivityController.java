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
          "allowWaitlist",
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
  private final EnrollService enrollments;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public ActivityController(
      ActivityService activities, EnrollService enrollments, IdempotencyService idempotency, ObjectMapper mapper) {
    this.activities = activities;
    this.enrollments = enrollments;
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

  @PostMapping("/batch")
  @RequireCampusBound
  public ResponseEntity<JsonNode> batch(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
    if (body.get("items") == null || !body.get("items").isArray() || body.get("items").isEmpty()) {
      throw ApiException.bad("items", "items 不能为空");
    }
    if (body.get("items").size() > 5) {
      throw ApiException.bad("items", "一次最多提交 5 场");
    }
    CurrentUser user = AuthContext.require();
    if (!"CLUB".equals(user.role())) {
      throw ApiException.forbidden("只有社团账号可以批量发布", "role");
    }
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/batch",
            body,
            () -> {
              java.util.List<Long> ids = new java.util.ArrayList<>();
              for (JsonNode item : body.get("items")) {
                Payloads.check(item, WRITE_REQUIRED, WRITE_FIELDS, WRITE_REQUIRED);
                ActivityRequests.Write request = bind(item, ActivityRequests.Write.class);
                ids.add(activities.create(user.id(), request).id());
              }
              return ApiResponse.ok(java.util.Map.of("ids", ids));
            }));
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
      @RequestParam(required = false) String onlyOpen,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.find().orElse(null);
    boolean openOnly = "true".equalsIgnoreCase(onlyOpen) || "1".equals(onlyOpen);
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
            HttpParams.pageSize(pageSize),
            openOnly);
    return noStore(ApiResponse.ok(activities.list(query, user == null ? 0L : user.id())));
  }

  @GetMapping("/hot")
  public ResponseEntity<ApiResponse> hot(@RequestParam(required = false) String pageSize) {
    return noStore(ApiResponse.ok(activities.hot(HttpParams.pageSize(pageSize))));
  }

  @GetMapping("/{id}")
  public ResponseEntity<ApiResponse> detail(@PathVariable String id) {
    CurrentUser user = AuthContext.find().orElse(null);
    return noStore(
        ApiResponse.ok(
            activities.detail(
                user == null ? 0L : user.id(), user == null ? null : user.role(), HttpParams.id("id", id))));
  }

  @PostMapping("/{id}/pin-request")
  public ResponseEntity<JsonNode> pin(
      @PathVariable String id, @RequestHeader("Idempotency-Key") String key) {
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/" + activityId + "/pin-request",
            mapper.createObjectNode(),
            () -> {
              activities.requestPin(user.id(), activityId);
              return ApiResponse.ok(java.util.Map.of("ok", true));
            }));
  }

  @GetMapping("/{id}/roster")
  public ResponseEntity<ApiResponse> roster(@PathVariable String id) {
    CurrentUser user = AuthContext.require();
    ActivityViews.Page page =
        enrollments.listEnrollments(user.id(), user.role(), HttpParams.id("id", id), 1, 500);
    StringBuilder csv = new StringBuilder("nickname,status,signupTime\n");
    for (Object item : page.list()) {
      ActivityViews.Enrollment row = (ActivityViews.Enrollment) item;
      String name = row.user() == null || row.user().nickname() == null ? "" : row.user().nickname().replace("\"", "");
      csv.append('"').append(name).append('"').append(',').append(row.status()).append(',').append(row.signupTime()).append('\n');
    }
    return noStore(ApiResponse.ok(java.util.Map.of("csv", csv.toString())));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<JsonNode> deleteDraft(
      @PathVariable String id, @RequestHeader("Idempotency-Key") String key) {
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/activities/" + activityId,
            mapper.createObjectNode(),
            () -> {
              activities.deleteDraft(user.id(), activityId);
              return ApiResponse.ok(java.util.Map.of("ok", true));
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
