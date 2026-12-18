package com.shu.campusbuddy.activity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.IdempotencyService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contracts 34-35: favorite an activity and list the favorites. */
@RestController
@RequestMapping("/api/v1/favorites")
public class FavoriteController {

  private final ActivityService activities;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public FavoriteController(ActivityService activities, IdempotencyService idempotency, ObjectMapper mapper) {
    this.activities = activities;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @PostMapping("/{id}")
  public ResponseEntity<JsonNode> favorite(
      @PathVariable String id, @RequestHeader("Idempotency-Key") String key) {
    long activityId = HttpParams.id("id", id);
    CurrentUser user = AuthContext.require();
    return ResponseEntity.status(200)
        .cacheControl(CacheControl.noStore())
        .body(
            idempotency
                .execute(
                    user.id(),
                    key,
                    "/api/v1/favorites/" + activityId,
                    mapper.createObjectNode(),
                    () -> ApiResponse.ok(new ActivityViews.Favorited(activities.favorite(user.id(), activityId))))
                .getBody());
  }

  @GetMapping
  public ResponseEntity<ApiResponse> list(
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.require();
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            ApiResponse.ok(
                activities.favorites(
                    user.id(), HttpParams.pageNum(pageNum), HttpParams.pageSize(pageSize))));
  }
}
