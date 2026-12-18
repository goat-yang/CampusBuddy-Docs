package com.shu.campusbuddy.reco;

import java.util.List;

/** Parsed request bodies, matching contracts/openapi.yaml. */
final class RecoRequests {

  private RecoRequests() {}

  static final class Event {
    public String batchId;
    public Long activityId;
    public String eventType;
    public Integer position;
    public String scene;
  }

  static final class Invite {
    public Long activityId;
    public List<Long> userIds;
  }

  static final class Config {
    public RecoWeights weights;
    public Integer recallSize;
    public Integer cacheTtlSec;
  }
}
