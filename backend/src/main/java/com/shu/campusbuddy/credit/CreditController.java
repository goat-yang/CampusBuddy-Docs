package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.common.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contracts 29-30: the caller's credit ledger and the public credit rule. */
@RestController
@RequestMapping("/api/v1")
public class CreditController {

  private final CreditService credit;

  public CreditController(CreditService credit) {
    this.credit = credit;
  }

  @GetMapping("/users/me/credit/logs")
  public ResponseEntity<ApiResponse> logs(
      @RequestParam(required = false) String pageNum,
      @RequestParam(required = false) String pageSize) {
    CurrentUser user = AuthContext.require();
    return CreditHttp.noStore(
        ApiResponse.ok(
            credit.logs(
                user.id(), CreditHttp.pageNum(pageNum), CreditHttp.pageSize(pageSize))));
  }

  @GetMapping("/credit/rule")
  public ResponseEntity<ApiResponse> rule() {
    AuthContext.require();
    return CreditHttp.noStore(ApiResponse.ok(credit.rule()));
  }
}
