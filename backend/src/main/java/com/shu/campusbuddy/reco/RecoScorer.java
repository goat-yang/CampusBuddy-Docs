package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.activity.Activity;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.activity.ActivityTagLink;
import com.shu.campusbuddy.activity.Signup;
import com.shu.campusbuddy.activity.SignupRepository;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.activity.HeatRanking;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.auth.UserTagLink;
import com.shu.campusbuddy.auth.UserTagRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.shu.campusbuddy.common.BeijingTime;
import org.springframework.stereotype.Component;

/**
 * The six-factor weighted score from docs/12-recommendation.md.
 *
 * <pre>
 * Score = w_tag*S_tag + w_time*S_time + w_geo*S_geo
 *       + w_credit*S_credit + w_hot*S_hot + w_cf*S_cf
 * </pre>
 *
 * Every factor is normalised to [0, 1]. When there is no similarity table the cf factor is skipped
 * and the remaining weights are re-normalised, so the total stays a weighted mean rather than a sum
 * that silently loses 14 points.
 */
@Component
class RecoScorer {

  /** Wall-clock half-life of the "starts soon" factor, in hours. */
  private static final double TIME_TAU_HOURS = 48.0;

  /** Activities that start within this window of one the user already joined are not recommended. */
  private static final long CONFLICT_MINUTES = 60;

  record Scored(
      long activityId, double total, RecoViews.Factors factors, String topFactor, Long matchedTagId) {}

  private final UserTagRepository userTags;
  private final RecoTagRepository activityTags;
  private final SignupRepository signups;
  private final ActivityRepository activities;
  private final UserRepository users;
  private final HeatRanking heat;

  RecoScorer(
      UserTagRepository userTags,
      RecoTagRepository activityTags,
      SignupRepository signups,
      ActivityRepository activities,
      UserRepository users,
      HeatRanking heat) {
    this.userTags = userTags;
    this.activityTags = activityTags;
    this.signups = signups;
    this.activities = activities;
    this.users = users;
    this.heat = heat;
  }

  Map<Long, Scored> score(long userId, List<Activity> candidates, RecoWeights weights) {
    Map<Long, Scored> out = new LinkedHashMap<>();
    if (candidates.isEmpty()) {
      return out;
    }
    UserAccount user = users.findById(userId).orElse(null);
    Set<Long> userTagIds = new HashSet<>();
    for (UserTagLink link : userTags.findByUserIdOrderBySortNoAsc(userId)) {
      userTagIds.add(link.getTagId());
    }
    Map<Long, Double> idf = inverseDocumentFrequency();
    Map<Long, Set<Long>> candidateTags = tagsOf(candidates.stream().map(Activity::getId).toList());
    Map<Long, Integer> occupied =
        heat.seatCounts(candidates.stream().map(Activity::getId).toList());
    Map<Long, Integer> credits = creditsOf(candidates.stream().map(Activity::getPublisherId).toList());
    List<Activity> joined = joinedActivities(userId);
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);

    for (Activity activity : candidates) {
      Set<Long> tags = candidateTags.getOrDefault(activity.getId(), Set.of());
      double tagScore = cosine(userTagIds, tags, idf);
      double timeScore = timeScore(now, activity, joined);
      double geoScore =
          user != null && user.getCampus() != null && user.getCampus().equals(activity.getCampus()) ? 1.0 : 0.0;
      double creditScore = credits.getOrDefault(activity.getPublisherId(), 100) / 100.0;
      double hotScore = heat.score(occupied.getOrDefault(activity.getId(), 0), activity.getMaxNum());
      double cfScore = 0.0;

      RecoViews.Factors factors = RecoViews.factors(tagScore, timeScore, geoScore, creditScore, hotScore, cfScore);
      double total = weightedMean(factors, weights);
      Map.Entry<String, Double> top =
          List.of(
                  Map.entry("tag", weights.tag() * factors.tag()),
                  Map.entry("time", weights.time() * factors.time()),
                  Map.entry("geo", weights.geo() * factors.geo()),
                  Map.entry("credit", weights.credit() * factors.credit()),
                  Map.entry("hot", weights.hot() * factors.hot()))
              .stream()
              .max(Map.Entry.comparingByValue())
              .orElse(Map.entry("time", 0.0));
      Long matched = tags.stream().filter(userTagIds::contains).findFirst().orElse(null);
      out.put(activity.getId(), new Scored(activity.getId(), total, factors, top.getKey(), matched));
    }
    return out;
  }

  /** Weighted mean over the factors that actually have data; cf is dropped when there is none. */
  static double weightedMean(RecoViews.Factors factors, RecoWeights weights) {
    double numerator =
        weights.tag() * factors.tag()
            + weights.time() * factors.time()
            + weights.geo() * factors.geo()
            + weights.credit() * factors.credit()
            + weights.hot() * factors.hot();
    double denominator = weights.tag() + weights.time() + weights.geo() + weights.credit() + weights.hot();
    if (denominator <= 0.0) {
      return 0.0;
    }
    return Math.max(0.0, Math.min(1.0, numerator / denominator));
  }

  private double timeScore(LocalDateTime now, Activity activity, List<Activity> joined) {
    for (Activity mine : joined) {
      long minutes = Math.abs(Duration.between(mine.getStartTime(), activity.getStartTime()).toMinutes());
      if (minutes < CONFLICT_MINUTES) {
        return 0.0;
      }
    }
    double hours = Math.abs(Duration.between(now, activity.getStartTime()).toMinutes()) / 60.0;
    return Math.max(0.0, Math.min(1.0, Math.exp(-hours / TIME_TAU_HOURS)));
  }

  private double cosine(Set<Long> userTagIds, Set<Long> activityTagIds, Map<Long, Double> idf) {
    if (userTagIds.isEmpty() || activityTagIds.isEmpty()) {
      return 0.0;
    }
    double numerator = 0.0;
    for (Long tagId : activityTagIds) {
      if (userTagIds.contains(tagId)) {
        double weight = idf.getOrDefault(tagId, 1.0);
        numerator += weight * weight;
      }
    }
    if (numerator == 0.0) {
      return 0.0;
    }
    double userNorm = 0.0;
    for (Long tagId : userTagIds) {
      double weight = idf.getOrDefault(tagId, 1.0);
      userNorm += weight * weight;
    }
    double activityNorm = 0.0;
    for (Long tagId : activityTagIds) {
      double weight = idf.getOrDefault(tagId, 1.0);
      activityNorm += weight * weight;
    }
    double denominator = Math.sqrt(userNorm * activityNorm);
    if (denominator <= 0.0) {
      return 0.0;
    }
    return Math.max(0.0, Math.min(1.0, numerator / denominator));
  }

  /**
   * Common tags are down-weighted: a tag carried by many activities says less about the user than a
   * narrow one, so it contributes less to the cosine (docs/12 section 2).
   */
  Map<Long, Double> inverseDocumentFrequency() {
    List<Object[]> rows = activityTags.tagFrequency();
    double total = 0.0;
    for (Object[] row : rows) {
      total += ((Number) row[1]).doubleValue();
    }
    Map<Long, Double> out = new HashMap<>();
    for (Object[] row : rows) {
      long tagId = ((Number) row[0]).longValue();
      double df = ((Number) row[1]).doubleValue();
      out.put(tagId, Math.log(1.0 + total / (1.0 + df)));
    }
    return out;
  }

  Map<Long, Set<Long>> tagsOf(Collection<Long> activityIds) {
    Map<Long, Set<Long>> out = new HashMap<>();
    for (ActivityTagLink link : activityTags.findByActivityIdInOrderByActivityIdAscSortNoAsc(activityIds)) {
      out.computeIfAbsent(link.getActivityId(), key -> new HashSet<>()).add(link.getTagId());
    }
    return out;
  }

  List<Activity> joinedActivities(long userId) {
    List<Long> ids = new ArrayList<>();
    for (Signup signup : signups.findByUserIdOrderBySignupTimeDesc(userId)) {
      if (ActivityVocabulary.OCCUPYING.contains(signup.getStatus())
          || ActivityVocabulary.APPLYING.equals(signup.getStatus())) {
        ids.add(signup.getActivityId());
      }
    }
    if (ids.isEmpty()) {
      return List.of();
    }
    return activities.findByIdInAndDeletedFalse(ids);
  }

  private Map<Long, Integer> creditsOf(Collection<Long> publisherIds) {
    Map<Long, Integer> out = new HashMap<>();
    List<Long> ids = publisherIds.stream().distinct().toList();
    if (ids.isEmpty()) {
      return out;
    }
    for (UserAccount user : users.findAllById(ids)) {
      out.put(user.getId(), user.getCreditScore());
    }
    return out;
  }
}
