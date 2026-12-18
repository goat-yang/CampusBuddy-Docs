package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.common.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The six ranking factors and their weights. The weights must sum to 1.00; a PUT that does not
 * is refused with 40001 (SRS 7.3, SP-04) instead of being silently normalised.
 */
public record RecoWeights(
    double tag, double time, double geo, double credit, double hot, double cf) {

  public static final RecoWeights DEFAULT = new RecoWeights(0.28, 0.18, 0.15, 0.13, 0.12, 0.14);

  private static final double EPSILON = 0.0001;

  public RecoWeights {
    check("tag", tag);
    check("time", time);
    check("geo", geo);
    check("credit", credit);
    check("hot", hot);
    check("cf", cf);
    double sum = tag + time + geo + credit + hot + cf;
    if (Math.abs(sum - 1.0) > EPSILON) {
      throw ApiException.bad("weights", "权重之和必须为 1.00，当前为 " + round(sum));
    }
  }

  /** Factor values that are not available are dropped and the remaining weights re-normalised. */
  public double weightOf(String factor) {
    return switch (factor) {
      case "tag" -> tag;
      case "time" -> time;
      case "geo" -> geo;
      case "credit" -> credit;
      case "hot" -> hot;
      default -> cf;
    };
  }

  static void check(String field, double value) {
    if (Double.isNaN(value) || value < 0.0 || value > 1.0) {
      throw ApiException.bad("weights." + field, "权重必须在 0 到 1 之间");
    }
  }

  static double round(double value) {
    return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
  }
}
