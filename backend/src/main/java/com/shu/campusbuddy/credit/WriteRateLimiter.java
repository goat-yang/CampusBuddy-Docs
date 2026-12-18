package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.common.ApiException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Dependency-free per-user limiter for user-generated content (SE-05, reports and reviews).
 * A user may create at most 10 reports/reviews per rolling minute; the eleventh answers 42900.
 */
@Component
public class WriteRateLimiter {

  static final int LIMIT = 10;
  static final int CORE_LIMIT = 60;
  private static final long WINDOW_MS = 60_000L;

  private final ConcurrentHashMap<String, Deque<Long>> hits = new ConcurrentHashMap<>();

  public void check(long userId, String action) {
    check(userId, action, LIMIT);
  }

  /** 核心写操作每人每分钟 60 次。评价和举报仍另外使用更紧的 10 次限制。 */
  public void checkCore(long userId) {
    check(userId, "CORE", CORE_LIMIT);
  }

  public void check(long userId, String action, int limit) {
    String key = action + ":" + userId;
    long now = System.currentTimeMillis();
    Deque<Long> window = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());
    synchronized (window) {
      while (!window.isEmpty() && now - window.peekFirst() >= WINDOW_MS) {
        window.pollFirst();
      }
      if (window.size() >= limit) {
        throw new ApiException(
            429, 42900, "操作过于频繁，请 1 分钟后再试", "rateLimit", true, 60);
      }
      window.addLast(now);
    }
  }
}
