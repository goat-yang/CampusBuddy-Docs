package com.shu.campusbuddy.reco;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;

/**
 * Redis-backed cache. Only built when campusbuddy.reco.redis-host is set. Any connection problem is
 * reported as {@link RecoCache.CacheFailure}, which the service turns into degraded=true instead of
 * an error response (RL-03).
 */
final class RedisRecoCache implements RecoCache, DisposableBean {

  private static final Logger log = LoggerFactory.getLogger(RedisRecoCache.class);

  private final String host;
  private final int port;
  private RedisClient client;
  private StatefulRedisConnection<String, String> connection;

  RedisRecoCache(String host, int port) {
    this.host = host;
    this.port = port;
  }

  @Override
  public Optional<List<Long>> get(long userId) {
    try {
      String raw = commands().get(key(userId));
      if (raw == null || raw.isBlank()) {
        return Optional.empty();
      }
      return Optional.of(Arrays.stream(raw.split(",")).map(Long::parseLong).toList());
    } catch (RecoCache.CacheFailure ex) {
      throw ex;
    } catch (RuntimeException ex) {
      throw new RecoCache.CacheFailure("reco cache get failed", ex);
    }
  }

  @Override
  public void put(long userId, List<Long> activityIds, int ttlSec) {
    try {
      String value = activityIds.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElse("");
      commands().setex(key(userId), ttlSec, value);
    } catch (RecoCache.CacheFailure ex) {
      throw ex;
    } catch (RuntimeException ex) {
      throw new RecoCache.CacheFailure("reco cache put failed", ex);
    }
  }

  @Override
  public void clear(long userId) {
    try {
      commands().del(key(userId));
    } catch (RecoCache.CacheFailure ex) {
      throw ex;
    } catch (RuntimeException ex) {
      throw new RecoCache.CacheFailure("reco cache clear failed", ex);
    }
  }

  private RedisCommands<String, String> commands() {
    if (connection != null && connection.isOpen()) {
      return connection.sync();
    }
    try {
      client = RedisClient.create("redis://" + host + ":" + port);
      connection = client.connect();
      return connection.sync();
    } catch (RuntimeException ex) {
      log.info("reco redis unavailable");
      throw new RecoCache.CacheFailure("reco redis unavailable", ex);
    }
  }

  private static String key(long userId) {
    return "cb:c:reco:" + userId;
  }

  @Override
  public void destroy() {
    if (connection != null) {
      connection.close();
    }
    if (client != null) {
      client.shutdown();
    }
  }
}
