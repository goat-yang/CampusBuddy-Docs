package com.shu.campusbuddy.auth;

import com.shu.campusbuddy.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AccessInterceptor implements HandlerInterceptor {

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod method)) {
      return true;
    }
    RequireRole role = method.getMethodAnnotation(RequireRole.class);
    if (role == null) {
      role = method.getBeanType().getAnnotation(RequireRole.class);
    }
    RequireCampusBound campus = method.getMethodAnnotation(RequireCampusBound.class);
    if (campus == null) {
      campus = method.getBeanType().getAnnotation(RequireCampusBound.class);
    }
    if (role == null && campus == null) {
      return true;
    }
    CurrentUser user = AuthContext.require();
    if (role != null && !permitted(role.value(), user.role())) {
      throw ApiException.forbidden("无权访问", "role");
    }
    if (campus != null && !user.campusBound()) {
      throw ApiException.forbidden("未绑定学号，请先绑定学号后再报名或发布", "campusId");
    }
    return true;
  }

  /** 现有管理员仍是 ADMIN。新的超级管理员用 SUPER，和 ADMIN 进同一批后台接口。 */
  private static boolean permitted(String[] allowed, String actual) {
    if (actual == null) {
      return false;
    }
    for (String item : allowed) {
      if (item.equals(actual)) {
        return true;
      }
      if ("ADMIN".equals(item) && "SUPER".equals(actual)) {
        return true;
      }
    }
    return false;
  }
}
