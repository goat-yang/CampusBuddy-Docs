package com.shu.campusbuddy.activity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.shu.campusbuddy.common.ApiResponse;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static com.shu.campusbuddy.activity.ActivityModel.*;
import static com.shu.campusbuddy.activity.ActivityValidator.page;

@RestController
@RequestMapping("/api/v1")
class ActivityController {
  private static final String KEY = "Idempotency-Key";
  private final ActivityService activities;
  private final SignupService signups;
  private final ActivityValidator validator;
  private final ActivityWrites writes;
  private final ActivityFiles images;

  ActivityController(ActivityService activities, SignupService signups, ActivityValidator validator,
                     ActivityWrites writes, ActivityFiles images) {
    this.activities = activities;
    this.signups = signups;
    this.validator = validator;
    this.writes = writes;
    this.images = images;
  }

  @PostMapping("/activities")
  JsonNode create(@RequestHeader(KEY) String key, @RequestBody JsonNode body) {
    return writes.execute(key, "POST /activities", body,
        () -> activities.create(validator.read(body, ActivityRequests.Write.class)));
  }

  @PutMapping("/activities/{id}")
  JsonNode update(@PathVariable long id, @RequestHeader(KEY) String key, @RequestBody JsonNode body) {
    return writes.execute(key, "PUT /activities/" + id, body,
        () -> activities.update(id, validator.read(body, ActivityRequests.Write.class)));
  }

  @PatchMapping("/activities/{id}/offline")
  JsonNode offline(@PathVariable long id, @RequestHeader(KEY) String key, @RequestBody JsonNode body) {
    return writes.execute(key, "PATCH /activities/" + id + "/offline", body,
        () -> activities.offline(id, validator.read(body, ActivityRequests.Offline.class)));
  }

  @GetMapping("/activities")
  ApiResponse list(@RequestParam(required = false) Type type, @RequestParam(required = false) String tag,
      @RequestParam(required = false) Campus campus, @RequestParam(required = false) String keyword,
      @RequestParam(required = false) TimeRange timeRange, @RequestParam(required = false) String startFrom,
      @RequestParam(required = false) String startTo, @RequestParam(required = false) Integer minCredit,
      @RequestParam(defaultValue = "time") Sort sort, @RequestParam(defaultValue = "1") int pageNum,
      @RequestParam(defaultValue = "10") int pageSize) {
    return ApiResponse.ok(activities.list(type, tag, campus, keyword, timeRange, startFrom, startTo,
        minCredit, sort, page(pageNum, pageSize)));
  }

  @GetMapping("/activities/{id}")
  ApiResponse detail(@PathVariable long id) {
    return ApiResponse.ok(activities.detail(id));
  }

  @GetMapping("/activities/hot")
  ApiResponse hot(@RequestParam(defaultValue = "10") int pageSize) {
    return ApiResponse.ok(activities.hot(pageSize));
  }

  @GetMapping("/users/me/activities")
  ApiResponse mine(@RequestParam Role role, @RequestParam(defaultValue = "1") int pageNum,
                   @RequestParam(defaultValue = "10") int pageSize) {
    return ApiResponse.ok(activities.mine(role, page(pageNum, pageSize)));
  }

  @PostMapping("/activities/{id}/enroll")
  JsonNode enroll(@PathVariable long id, @RequestHeader(KEY) String key, @RequestBody JsonNode body) {
    return writes.execute(key, "POST /activities/" + id + "/enroll", body,
        () -> signups.enroll(id, validator.read(body, ActivityRequests.Enroll.class)));
  }

  @DeleteMapping("/activities/{id}/enroll")
  JsonNode cancel(@PathVariable long id, @RequestHeader(KEY) String key) {
    return writes.execute(key, "DELETE /activities/" + id + "/enroll", null, () -> signups.cancel(id));
  }

  @GetMapping("/activities/{id}/enrollments")
  ApiResponse enrollments(@PathVariable long id, @RequestParam(defaultValue = "1") int pageNum,
                          @RequestParam(defaultValue = "10") int pageSize) {
    return ApiResponse.ok(signups.list(id, page(pageNum, pageSize)));
  }

  @PostMapping("/enrollments/{id}/audit")
  JsonNode audit(@PathVariable long id, @RequestHeader(KEY) String key, @RequestBody JsonNode body) {
    return writes.execute(key, "POST /enrollments/" + id + "/audit", body,
        () -> signups.audit(id, validator.read(body, ActivityRequests.Review.class)));
  }

  @PostMapping("/activities/{id}/sign")
  JsonNode sign(@PathVariable long id, @RequestHeader(KEY) String key, @RequestBody JsonNode body) {
    return writes.execute(key, "POST /activities/" + id + "/sign", body,
        () -> signups.sign(id, validator.read(body, ActivityRequests.Sign.class)));
  }

  @PostMapping("/activities/{id}/finish")
  JsonNode finish(@PathVariable long id, @RequestHeader(KEY) String key, @RequestBody JsonNode body) {
    return writes.execute(key, "POST /activities/" + id + "/finish", body,
        () -> signups.finish(id, validator.read(body, ActivityRequests.Finish.class)));
  }

  @PostMapping(path = "/files/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  JsonNode upload(@RequestHeader(KEY) String key, @RequestPart MultipartFile file) {
    ActivityAccess.bound(ActivityAccess.current());
    var upload = images.read(file);
    var metadata = JsonNodeFactory.instance.objectNode().put("sha256", upload.hash()).put("format", upload.format());
    return writes.execute(key, "POST /files/image", metadata, () -> images.save(upload));
  }

  @PostMapping("/favorites/{id}")
  JsonNode favorite(@PathVariable long id, @RequestHeader(KEY) String key) {
    return writes.execute(key, "POST /favorites/" + id, null, () -> activities.favorite(id));
  }

  @GetMapping("/favorites")
  ApiResponse favorites(@RequestParam(defaultValue = "1") int pageNum, @RequestParam(defaultValue = "10") int pageSize) {
    return ApiResponse.ok(activities.favorites(page(pageNum, pageSize)));
  }
}
