package com.shu.campusbuddy.activity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/**
 * Heat ranking. This is the P0 fallback the home feed needs when personalized ranking fails or
 * Redis is gone (RL-03, PF-02): it reads MySQL only, so it keeps working with the cache down.
 *
 * Sorting uses the Wilson lower bound of enroll_num / max_num instead of the raw ratio, so an
 * activity with one of two seats filled does not outrank one with nine of twelve filled.
 */
@Component
public class HeatRanking {

  /** z for a 95% one-sided bound. */
  private static final double Z = 1.96;

  private static final int CANDIDATE_CAP = 500;

  private final ActivityRepository activities;
  private final SignupRepository signups;
  private final ActivityAssembler assembler;

  HeatRanking(ActivityRepository activities, SignupRepository signups, ActivityAssembler assembler) {
    this.activities = activities;
    this.signups = signups;
    this.assembler = assembler;
  }

  /** Wilson score lower bound of the seat fill rate, in [0, 1]. */
  public double score(int enrollNum, int maxNum) {
    if (maxNum <= 0) {
      return 0.0;
    }
    int success = Math.max(0, Math.min(enrollNum, maxNum));
    double n = maxNum;
    double p = success / n;
    double denominator = 1.0 + (Z * Z) / n;
    double centre = p + (Z * Z) / (2 * n);
    double spread = Z * Math.sqrt((p * (1 - p) + (Z * Z) / (4 * n)) / n);
    double lower = (centre - spread) / denominator;
    return Math.max(0.0, Math.min(1.0, lower));
  }

  /** Joinable activities ordered by heat. Used by GET /activities/hot. */
  public List<ActivityViews.Card> hotCards(int limit) {
    List<Activity> ranked = joinableActivities(limit);
    return assembler.cards(ranked);
  }

  /**
   * Joinable activities ordered by heat. Exposed for module C, which uses this list as the
   * degraded recommendation result and as the heat factor of the weighted score.
   */
  public List<Activity> joinableActivities(int limit) {
    int size = Math.max(1, Math.min(limit, CANDIDATE_CAP));
    LocalDateTime now = LocalDateTime.now(com.shu.campusbuddy.common.BeijingTime.ZONE);
    List<Activity> open =
        activities.findOpen(ActivityVocabulary.PUBLIC_STATUSES, now, now.plusYears(5), PageRequest.of(0, CANDIDATE_CAP));
    if (open.isEmpty()) {
      return List.of();
    }
    Map<Long, Integer> occupied = seatCounts(open.stream().map(Activity::getId).toList());
    List<Activity> joinable = new ArrayList<>();
    for (Activity activity : open) {
      int used = occupied.getOrDefault(activity.getId(), 0);
      if (used < activity.getMaxNum() && now.isBefore(activity.getEnrollDeadline())) {
        joinable.add(activity);
      }
    }
    joinable.sort(
        Comparator.<Activity>comparingDouble(
                activity -> score(occupied.getOrDefault(activity.getId(), 0), activity.getMaxNum()))
            .reversed()
            .thenComparing(Activity::getStartTime));
    return joinable.size() > size ? new ArrayList<>(joinable.subList(0, size)) : joinable;
  }

  /** Occupied seat count per activity id, including the publisher's seat. */
  public Map<Long, Integer> seatCounts(List<Long> activityIds) {
    Map<Long, Integer> out = new HashMap<>();
    if (activityIds.isEmpty()) {
      return out;
    }
    for (Long id : activityIds) {
      if (id != null) {
        out.put(id, 1);
      }
    }
    for (Object[] row : signups.countSeatsGrouped(activityIds, ActivityVocabulary.OCCUPYING)) {
      out.put((Long) row[0], ActivityVocabulary.withPublisher(((Number) row[1]).intValue()));
    }
    return out;
  }
}
