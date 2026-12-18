package com.shu.campusbuddy.reco;

import java.util.List;
import java.util.Optional;

/**
 * Per-user recommendation cache. Two implementations exist so the deployment decides: in-memory
 * when no Redis is configured, Redis when it is. RL-03 only cares that a failure here never turns
 * the endpoint into a 5xx; the caller catches {@link CacheFailure} and degrades to the heat list.
 */
public interface RecoCache {

  Optional<List<Long>> get(long userId);

  void put(long userId, List<Long> activityIds, int ttlSec);

  void clear(long userId);

  /** Thrown when the cache backend is configured but unreachable. */
  class CacheFailure extends RuntimeException {
    public CacheFailure(String message, Throwable cause) {
      super(message, cause);
    }
  }
}
