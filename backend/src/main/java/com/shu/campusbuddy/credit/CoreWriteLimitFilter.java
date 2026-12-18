package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.common.ErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 已登录用户的写请求共享每分钟 60 次上限。读请求不计数。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class CoreWriteLimitFilter extends OncePerRequestFilter {

  private final WriteRateLimiter limiter;
  private final ErrorWriter errors;

  public CoreWriteLimitFilter(WriteRateLimiter limiter, ErrorWriter errors) {
    this.limiter = limiter;
    this.errors = errors;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String method = request.getMethod();
    boolean write = "POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method) || "DELETE".equals(method);
    String path = request.getRequestURI();
    if (write && path != null && path.startsWith("/api/v1/") && !path.startsWith("/api/v1/auth/")) {
      try {
        AuthContext.find().ifPresent(user -> limiter.checkCore(user.id()));
      } catch (RuntimeException ex) {
        if (ex instanceof com.shu.campusbuddy.common.ApiException api) {
          errors.write(response, api);
          return;
        }
        throw ex;
      }
    }
    chain.doFilter(request, response);
  }
}
