package com.shu.campusbuddy.reco;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks the cache backend from configuration so the same jar runs with or without Redis. */
@Configuration
class RecoCacheConfig {

  @Bean
  RecoCache recoCache(
      @Value("${campusbuddy.reco.redis-host:}") String redisHost,
      @Value("${campusbuddy.reco.redis-port:6379}") int redisPort) {
    if (redisHost != null && !redisHost.isBlank()) {
      return new RedisRecoCache(redisHost.trim(), redisPort);
    }
    return new MemoryRecoCache();
  }
}
