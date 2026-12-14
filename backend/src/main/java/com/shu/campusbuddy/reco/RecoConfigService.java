package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.common.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and writes the ranking profile. The row is cached for 60 seconds, which is exactly the
 * SP-04 promise: a saved weight change is used within a minute without a restart.
 */
@Service
public class RecoConfigService {

  private static final long CACHE_TTL_MS = 60_000L;
  private static final long ROW_ID = 1L;

  private final RecoConfigRepository repository;

  private volatile RecoViews.Config cached;
  private volatile long cachedAt;

  public RecoConfigService(RecoConfigRepository repository) {
    this.repository = repository;
  }

  public RecoViews.Config current() {
    long now = System.currentTimeMillis();
    RecoViews.Config snapshot = cached;
    if (snapshot != null && now - cachedAt < CACHE_TTL_MS) {
      return snapshot;
    }
    synchronized (this) {
      if (cached != null && System.currentTimeMillis() - cachedAt < CACHE_TTL_MS) {
        return cached;
      }
      RecoConfigRow row = repository.findById(ROW_ID).orElse(null);
      RecoViews.Config loaded =
          row == null
              ? new RecoViews.Config(RecoWeights.DEFAULT, 300, 600)
              : new RecoViews.Config(
                  new RecoWeights(
                      row.getTagWeight().doubleValue(),
                      row.getTimeWeight().doubleValue(),
                      row.getGeoWeight().doubleValue(),
                      row.getCreditWeight().doubleValue(),
                      row.getHotWeight().doubleValue(),
                      row.getCfWeight().doubleValue()),
                  row.getRecallSize(),
                  row.getCacheTtlSec());
      cached = loaded;
      cachedAt = System.currentTimeMillis();
      return loaded;
    }
  }

  @Transactional
  public RecoViews.Config save(long operatorId, RecoRequests.Config request) {
    if (request == null || request.weights == null) {
      throw ApiException.bad("weights", "缺少 weights");
    }
    // The RecoWeights constructor rejects a sum other than 1.00 with 40001.
    RecoWeights weights = request.weights;
    int recallSize = request.recallSize == null ? current().recallSize() : request.recallSize;
    if (recallSize < 10 || recallSize > 500) {
      throw ApiException.bad("recallSize", "recallSize 需要在 10 到 500 之间");
    }
    int cacheTtlSec = request.cacheTtlSec == null ? current().cacheTtlSec() : request.cacheTtlSec;
    if (cacheTtlSec < 30 || cacheTtlSec > 3600) {
      throw ApiException.bad("cacheTtlSec", "cacheTtlSec 需要在 30 到 3600 之间");
    }
    RecoConfigRow row = repository.findById(ROW_ID).orElseGet(RecoConfigRow::new);
    row.setId(ROW_ID);
    row.setTagWeight(decimal(weights.tag()));
    row.setTimeWeight(decimal(weights.time()));
    row.setGeoWeight(decimal(weights.geo()));
    row.setCreditWeight(decimal(weights.credit()));
    row.setHotWeight(decimal(weights.hot()));
    row.setCfWeight(decimal(weights.cf()));
    row.setRecallSize(recallSize);
    row.setCacheTtlSec(cacheTtlSec);
    row.touch(operatorId);
    repository.save(row);
    RecoViews.Config saved = new RecoViews.Config(weights, recallSize, cacheTtlSec);
    synchronized (this) {
      cached = saved;
      cachedAt = System.currentTimeMillis();
    }
    return saved;
  }

  private static BigDecimal decimal(double value) {
    return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
  }
}
