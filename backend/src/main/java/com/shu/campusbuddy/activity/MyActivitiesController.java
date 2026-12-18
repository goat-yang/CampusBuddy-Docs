package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.common.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contract 15: GET /users/me/activities?role=published|enrolled. */
@RestController
@RequestMapping("/api/v1/users/me/activities")
public class MyActivitiesController {

  private final ActivityService activities;

  public MyActivitiesController(ActivityService activities) {
    this.activities = activities;
  }

  @GetMapping
  public ResponseEntity<ApiResponse> mine(
      @RequestParam(required = false) String role,
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.require();
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(
            ApiResponse.ok(
                activities.myActivities(
                    user.id(), role, HttpParams.pageNum(pageNum), HttpParams.pageSize(pageSize))));
  }
}
