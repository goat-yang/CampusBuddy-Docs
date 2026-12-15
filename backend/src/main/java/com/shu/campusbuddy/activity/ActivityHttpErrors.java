package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiResponse;
import com.shu.campusbuddy.common.ErrorData;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@Order(-100)
@RestControllerAdvice(assignableTypes = ActivityController.class)
class ActivityHttpErrors {
  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ApiResponse> mismatch(MethodArgumentTypeMismatchException ex) {
    return bad(ex.getName(), "查询或路径参数格式不正确");
  }

  @ExceptionHandler(MissingServletRequestParameterException.class)
  ResponseEntity<ApiResponse> missing(MissingServletRequestParameterException ex) {
    return bad(ex.getParameterName(), "缺少查询参数");
  }

  @ExceptionHandler(MissingServletRequestPartException.class)
  ResponseEntity<ApiResponse> upload() {
    return bad("file", "请上传不超过 2 MB 的图片");
  }

  private static ResponseEntity<ApiResponse> bad(String field, String message) {
    return ResponseEntity.badRequest().body(ApiResponse.fail(40001, message, new ErrorData(field, false, null)));
  }
}
