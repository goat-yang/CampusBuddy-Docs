package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.activity.ActivityViews;
import java.util.List;

/** Response shapes for contracts 22-28 and /admin/reco/config. */
public final class RecoViews {

  private RecoViews() {}

  public record ForYou(String batchId, boolean degraded, List<ActivityViews.Card> list) {}

  public record Factors(double tag, double time, double geo, double credit, double hot, double cf) {}

  public record Reason(String reason, Factors factors) {}

  public record Config(RecoWeights weights, int recallSize, int cacheTtlSec) {}

  public record Cards(List<ActivityViews.Card> list) {}

  public record Briefs(List<ActivityViews.ActorBrief> list) {}

  public record Sent(int sent) {}

  public record Ok(boolean ok) {}

  static Factors factors(double tag, double time, double geo, double credit, double hot, double cf) {
    return new Factors(round(tag), round(time), round(geo), round(credit), round(hot), round(cf));
  }

  static double round(double value) {
    if (Double.isNaN(value)) {
      return 0.0;
    }
    return Math.round(value * 10000.0) / 10000.0;
  }
}
