package com.shu.campusbuddy.credit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

/** Path/query parsing and the no-store wrappers shared by module D's controllers. */
final class CreditHttp {

  private CreditHttp() {}

  static long id(String field, String raw) {
    try {
      long value = Long.parseLong(raw);
      if (value <= 0) {
        throw ApiException.bad(field, field + " 不合法");
      }
      return value;
    } catch (NumberFormatException ex) {
      throw ApiException.bad(field, field + " 不合法");
    }
  }

  static int pageNum(String raw) {
    if (raw == null || raw.isBlank()) {
      return 1;
    }
    try {
      int value = Integer.parseInt(raw.trim());
      if (value < 1) {
        throw ApiException.bad("pageNum", "pageNum 从 1 开始");
      }
      return value;
    } catch (NumberFormatException ex) {
      throw ApiException.bad("pageNum", "pageNum 不合法");
    }
  }

  static int pageSize(String raw) {
    if (raw == null || raw.isBlank()) {
      return 10;
    }
    try {
      int value = Integer.parseInt(raw.trim());
      if (value < 1 || value > 50) {
        throw ApiException.bad("pageSize", "pageSize 需要在 1 到 50 之间");
      }
      return value;
    } catch (NumberFormatException ex) {
      throw ApiException.bad("pageSize", "pageSize 不合法");
    }
  }

  /** Optional integer filter; a blank query value means "not set". */
  static Integer intQuery(String field, String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return Integer.valueOf(raw.trim());
    } catch (NumberFormatException ex) {
      throw ApiException.bad(field, field + " 不合法");
    }
  }

  static <T> T bind(ObjectMapper mapper, JsonNode body, Class<T> type) {
    try {
      return mapper.convertValue(body, type);
    } catch (IllegalArgumentException ex) {
      throw ApiException.bad("body", "请求体无法解析");
    }
  }

  static ResponseEntity<ApiResponse> noStore(ApiResponse body) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  static ResponseEntity<JsonNode> noStore(ResponseEntity<JsonNode> body) {
    return ResponseEntity.status(body.getStatusCode()).cacheControl(CacheControl.noStore()).body(body.getBody());
  }
}
