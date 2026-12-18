package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.common.ApiException;
import java.util.Set;

/** Text and enum checks shared by module D services. Messages are user-facing Chinese. */
final class CreditText {

  private CreditText() {}

  static String required(String value, String field, int max) {
    if (value == null || value.trim().isEmpty()) {
      throw ApiException.bad(field, "缺少 " + field);
    }
    String trimmed = value.trim();
    if (trimmed.codePointCount(0, trimmed.length()) > max) {
      throw ApiException.bad(field, field + " 过长");
    }
    return trimmed;
  }

  static String optional(String value, String field, int max) {
    if (value == null || value.trim().isEmpty()) {
      return null;
    }
    String trimmed = value.trim();
    if (trimmed.codePointCount(0, trimmed.length()) > max) {
      throw ApiException.bad(field, field + " 过长");
    }
    return trimmed;
  }

  static String oneOf(String field, String value, Set<String> allowed) {
    if (value == null || !allowed.contains(value)) {
      throw ApiException.bad(field, field + " 不合法");
    }
    return value;
  }

  static long positive(String field, Long value) {
    if (value == null || value <= 0) {
      throw ApiException.bad(field, field + " 不合法");
    }
    return value;
  }

  /** Truncates an internal reason so a caller cannot overflow the VARCHAR(200) ledger column. */
  static String ledgerReason(String reason, String fallback) {
    String text = reason == null || reason.isBlank() ? fallback : reason.trim();
    return text.codePointCount(0, text.length()) > 200 ? text.substring(0, 200) : text;
  }
}
