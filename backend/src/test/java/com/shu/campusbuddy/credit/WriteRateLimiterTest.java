package com.shu.campusbuddy.credit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.shu.campusbuddy.common.ApiException;
import org.junit.jupiter.api.Test;

/** SE-05: user generated content is capped per user without pulling in a rate limit dependency. */
class WriteRateLimiterTest {

  @Test
  void theEleventhReportOrReviewInAMinuteIsRejected() {
    WriteRateLimiter limiter = new WriteRateLimiter();
    for (int i = 0; i < WriteRateLimiter.LIMIT; i++) {
      assertDoesNotThrow(() -> limiter.check(7L, "REPORT"));
    }
    ApiException ex = assertThrows(ApiException.class, () -> limiter.check(7L, "REPORT"));
    assertEquals(429, ex.getHttpStatus());
    assertEquals(42900, ex.getCode());
    // Another action and another user have independent windows.
    assertDoesNotThrow(() -> limiter.check(7L, "REVIEW"));
    assertDoesNotThrow(() -> limiter.check(8L, "REPORT"));
  }
}
