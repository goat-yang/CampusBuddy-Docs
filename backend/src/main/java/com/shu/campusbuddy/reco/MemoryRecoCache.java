package com.shu.campusbuddy.reco;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** Default cache: no external hop, so a single-machine demo needs no Redis to serve the feed. */
final class MemoryRecoCache implements RecoCache {

  private static final int MAX_USERS = 5000;

  private final Map<Long, Entry> entries = new ConcurrentHashMap<>();

  @Override
  public Optional<List<Long>> get(long userId) {
    Entry entry = entries.get(userId);
    if (entry == null) {
      return Optional.empty();
    }
    if (entry.expiresAt < System.currentTimeMillis()) {
      entries.remove(userId);
      return Optional.empty();
    }
    return Optional.of(entry.activityIds);
  }

  @Override
  public void put(long userId, List<Long> activityIds, int ttlSec) {
    if (entries.size() > MAX_USERS) {
      entries.clear();
    }
    // A little jitter stops every entry expiring in the same second.
    long jitterMs = ThreadLocalRandom.current().nextInt(0, Math.max(1, ttlSec / 10)) * 1000L;
    entries.put(userId, new Entry(List.copyOf(activityIds), System.currentTimeMillis() + ttlSec * 1000L + jitterMs));
  }

  @Override
  public void clear(long userId) {
    entries.remove(userId);
  }

  private record Entry(List<Long> activityIds, long expiresAt) {}
}
