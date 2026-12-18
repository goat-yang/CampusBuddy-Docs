package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.auth.RequireRole;
import com.shu.campusbuddy.common.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Contract 42: overview, per type and credit distribution. All numbers come from the backend. */
@RestController
@RequestMapping("/api/v1/admin/stats")
@RequireRole("ADMIN")
public class AdminStatsController {

  private final StatsService stats;

  public AdminStatsController(StatsService stats) {
    this.stats = stats;
  }

  @GetMapping("/overview")
  public ResponseEntity<ApiResponse> overview() {
    return CreditHttp.noStore(ApiResponse.ok(stats.overview()));
  }

  @GetMapping("/activity-type")
  public ResponseEntity<ApiResponse> activityType() {
    return CreditHttp.noStore(ApiResponse.ok(stats.activityType()));
  }

  @GetMapping("/credit-distribution")
  public ResponseEntity<ApiResponse> creditDistribution() {
    return CreditHttp.noStore(ApiResponse.ok(stats.creditDistribution()));
  }
}
