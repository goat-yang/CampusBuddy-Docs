package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisException;
import io.lettuce.core.RedisURI;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.api.StatefulRedisConnection;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class SeatReservations {
  private static final String RESERVE = """
      local remaining = tonumber(ARGV[1])
      if remaining < 1 then return -1 end
      redis.call('SET', KEYS[1], remaining, 'EX', ARGV[2])
      return redis.call('DECR', KEYS[1])
      """;
  private final RedisClient client;
  private final String prefix;
  private final long ttlSeconds;
  private StatefulRedisConnection<String, String> connection;

  SeatReservations(
      @Value("${campusbuddy.activity.redis-uri:}") String configuredUri,
      @Value("${spring.data.redis.host:127.0.0.1}") String host,
      @Value("${spring.data.redis.port:6379}") int port,
      @Value("${campusbuddy.activity.redis-prefix:campusbuddy:activity}") String prefix,
      @Value("${campusbuddy.activity.seat-ttl-seconds:60}") long ttlSeconds) {
    RedisURI uri = configuredUri.isBlank() ? RedisURI.Builder.redis(host, port).build() : RedisURI.create(configuredUri);
    uri.setTimeout(Duration.ofSeconds(2));
    this.client = RedisClient.create(uri);
    this.prefix = prefix;
    this.ttlSeconds = ttlSeconds;
  }

  void take(long activity, int databaseRemaining) {
    // The caller holds the activity's MySQL row lock. Each reservation starts from
    // the committed DB count, so a DB rollback or a lost Redis reply cannot leak a seat.
    try {
      Long remaining = connection().sync().eval(RESERVE, ScriptOutputType.INTEGER,
          new String[] {prefix + ":seat:" + activity}, Integer.toString(databaseRemaining), Long.toString(ttlSeconds));
      if (remaining == null || remaining != databaseRemaining - 1L || remaining < 0) {
        throw ApiException.system("名额预扣失败");
      }
    } catch (RedisException ex) {
      throw new ApiException(500, 50000, "名额服务暂不可用，请重试", null, true, null);
    }
  }

  List<Long> hotIds(int limit) {
    try {
      return connection().sync().zrevrange(prefix + ":hot", 0, limit - 1L).stream()
          .map(SeatReservations::positiveId).filter(Objects::nonNull).toList();
    } catch (RedisException ex) {
      return List.of(); // The caller supplies a DB-backed hot list.
    }
  }

  void refreshHot(long id, int score, boolean visible) {
    try {
      if (visible) {
        connection().sync().zadd(prefix + ":hot", score, Long.toString(id));
        connection().sync().expire(prefix + ":hot", Duration.ofHours(24).toSeconds());
      } else {
        connection().sync().zrem(prefix + ":hot", Long.toString(id));
      }
    } catch (RedisException ignored) {
      // This is a read-side projection. A committed enrollment remains committed.
    }
  }

  private synchronized StatefulRedisConnection<String, String> connection() {
    if (connection == null || !connection.isOpen()) {
      connection = client.connect();
    }
    return connection;
  }

  private static Long positiveId(String value) {
    try {
      long id = Long.parseLong(value);
      return id > 0 ? id : null;
    } catch (NumberFormatException ex) {
      return null;
    }
  }

  @PreDestroy
  void close() {
    client.shutdown();
  }
}
