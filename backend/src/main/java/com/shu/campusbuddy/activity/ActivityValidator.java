package com.shu.campusbuddy.activity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.BeijingTime;
import jakarta.validation.Validator;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashSet;
import org.springframework.stereotype.Component;

import static com.shu.campusbuddy.activity.ActivityModel.*;

@Component
class ActivityValidator {
  static final DateTimeFormatter FORMAT =
      DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);
  private final Clock clock;
  private final ObjectMapper json;
  private final Validator validator;

  ActivityValidator(Clock clock, ObjectMapper json, Validator validator) {
    this.clock = clock;
    this.json = json.copy()
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
        .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS);
    this.validator = validator;
  }

  LocalDateTime now() {
    return BeijingTime.ofInstant(clock.instant()).truncatedTo(ChronoUnit.SECONDS);
  }

  <T> T read(JsonNode body, Class<T> type) {
    if (body == null || !body.isObject()) {
      throw ApiException.bad(null, "请求必须为 JSON 对象");
    }
    T request;
    try {
      request = json.treeToValue(body, type);
    } catch (com.fasterxml.jackson.databind.JsonMappingException ex) {
      String field = ex.getPath().isEmpty() ? null : ex.getPath().getFirst().getFieldName();
      throw ApiException.bad(field, "请求包含未知字段或字段类型不正确");
    } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
      throw ApiException.bad(null, "JSON 请求无效");
    }
    validator.validate(request).stream()
        .min(Comparator.comparing(error -> error.getPropertyPath().toString()))
        .ifPresent(error -> {
          String field = error.getPropertyPath().toString();
          throw ApiException.bad(field, field + " 不符合接口要求");
        });
    return request;
  }

  Times activity(ActivityRequests.Write request, LocalDateTime now, boolean checkFuture) {
    if (request.status() != Status.DRAFT && request.status() != Status.PENDING) {
      throw ApiException.bad("status", "请求状态只能为 DRAFT 或 PENDING");
    }
    if (request.minNum() > request.maxNum()) {
      throw ApiException.bad("minNum", "成团下限不能超过人数上限");
    }
    if (new HashSet<>(request.tagIds()).size() != request.tagIds().size()) {
      throw ApiException.bad("tagIds", "标签不能重复");
    }
    request.imageUrls().forEach(ActivityValidator::imageUrl);
    LocalDateTime start = time(request.startTime(), "startTime");
    LocalDateTime end = time(request.endTime(), "endTime");
    LocalDateTime deadline = time(request.enrollDeadline(), "enrollDeadline");
    if (checkFuture && start.isBefore(now.plusMinutes(30))) {
      throw ApiException.bad("startTime", "开始时间至少在 30 分钟后");
    }
    if (!end.isAfter(start)) {
      throw ApiException.bad("endTime", "结束时间须晚于开始时间");
    }
    if (deadline.isAfter(start) || (checkFuture && request.status() == Status.PENDING
        && !deadline.isAfter(now))) {
      throw ApiException.bad("enrollDeadline", "报名截止须晚于现在且不晚于活动开始");
    }
    return new Times(start, end, deadline);
  }

  static Page page(int number, int size) {
    if (number < 1) {
      throw ApiException.bad("pageNum", "页码从 1 开始");
    }
    if (size < 1 || size > 50) {
      throw ApiException.bad("pageSize", "每页支持 1–50 条");
    }
    return new Page(number, size);
  }

  static LocalDateTime time(String text, String field) {
    if (text == null) {
      throw ApiException.bad(field, "缺少北京时间");
    }
    try {
      LocalDateTime result = LocalDateTime.parse(text, FORMAT);
      if (result.getYear() < 1000) {
        throw ApiException.bad(field, "年份小于数据库支持的范围");
      }
      return result;
    } catch (DateTimeParseException ex) {
      throw ApiException.bad(field, "须使用有效的北京时间 yyyy-MM-dd HH:mm:ss");
    }
  }

  private static void imageUrl(String value) {
    try {
      URI uri = URI.create(value);
      if (uri.isAbsolute() && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))
          && uri.getHost() != null && uri.getUserInfo() == null) {
        return;
      }
      if (value.matches("/activity-images/[0-9a-f-]{36}\\.jpg")) {
        return;
      }
    } catch (IllegalArgumentException ex) {
      // Translate parser details to the public validation message.
    }
    throw ApiException.bad("imageUrls", "图片必须使用有效的上传地址");
  }

  record Times(LocalDateTime start, LocalDateTime end, LocalDateTime deadline) {}
}
