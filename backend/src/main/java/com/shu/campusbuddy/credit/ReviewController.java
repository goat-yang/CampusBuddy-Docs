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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contracts 36-37: create a review and list an activity's reviews. */
@RestController
@RequestMapping("/api/v1")
public class ReviewController {

  private static final Set<String> REVIEW_REQUIRED =
      Set.of("activityId", "score", "content", "tags");
  private static final Set<String> REVIEW_FIELDS =
      Set.of("activityId", "toUserId", "score", "content", "tags");

  private final ReviewService reviews;
  private final IdempotencyService idempotency;
  private final ObjectMapper mapper;

  public ReviewController(
      ReviewService reviews, IdempotencyService idempotency, ObjectMapper mapper) {
    this.reviews = reviews;
    this.idempotency = idempotency;
    this.mapper = mapper;
  }

  @PostMapping("/reviews")
  public ResponseEntity<JsonNode> create(
      @RequestHeader("Idempotency-Key") String key, @RequestBody JsonNode body) {
    Payloads.check(body, REVIEW_REQUIRED, REVIEW_FIELDS, REVIEW_REQUIRED);
    CreditRequests.Review request = CreditHttp.bind(mapper, body, CreditRequests.Review.class);
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        idempotency.execute(
            user.id(),
            key,
            "/api/v1/reviews",
            body,
            () -> {
              reviews.create(user.id(), request);
              return ApiResponse.ok(CreditViews.Ok.yes());
            }));
  }

  @GetMapping("/activities/{id}/reviews")
  public ResponseEntity<ApiResponse> list(
      @PathVariable String id,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    AuthContext.require();
    return CreditHttp.noStore(
        ApiResponse.ok(
            reviews.list(
                CreditHttp.id("id", id),
                CreditHttp.pageNum(pageNum),
                CreditHttp.pageSize(pageSize))));
  }
}
