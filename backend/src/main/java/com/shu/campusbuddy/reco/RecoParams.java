package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.common.ApiException;

/** Path and query parsing for the reco endpoints, with the 40001 messages clients map to text. */
final class RecoParams {

  private RecoParams() {}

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
}
