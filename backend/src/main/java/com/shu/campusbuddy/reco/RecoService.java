package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.activity.Activity;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.activity.ActivityViews;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.activity.HeatRanking;
import com.shu.campusbuddy.activity.Signup;
import com.shu.campusbuddy.activity.SignupRepository;
import com.shu.campusbuddy.auth.InterestTag;
import com.shu.campusbuddy.auth.TagRepository;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.auth.UserTagLink;
import com.shu.campusbuddy.auth.UserTagRepository;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.BeijingTime;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recommendation pipeline: recall, coarse filter, six-factor ranking, rerank, explain.
 *
 * <p>The P0 guarantee is that this endpoint always answers 200 with a joinable list. Any failure in
 * the cache, an over-budget run, or a ranking exception falls back to the heat ranking and sets
 * {@code degraded=true} (RL-03, PF-02); the client is told to render normally, not to show an error.
 */
@Service
public class RecoService {

  private static final Logger log = LoggerFactory.getLogger(RecoService.class);

  private static final int RESULT_SIZE = 100;
  private static final int RECALL_CAP = 500;
  private static final Set<String> EVENT_TYPES = Set.of("EXPOSE", "CLICK", "SIGNUP", "IGNORE", "DISLIKE");
  private static final Set<String> SCENES = Set.of("home", "search");
  private static final int INVITE_DAILY_LIMIT = 10;
  private static final int INVITE_CHECK_DAYS = 7;

  private final RecoConfigService configs;
  private final RecoCache cache;
  private final RecoScorer scorer;
  private final RecoCards cards;
  private final RecoEventRepository events;
  private final RecoInviteRepository invites;
  private final ActivityRepository activities;
  private final SignupRepository signups;
  private final UserRepository users;
  private final UserTagRepository userTags;
  private final TagRepository tags;
  private final HeatRanking heat;
  private final JdbcTemplate jdbc;
  private final ApplicationEventPublisher publisher;

  private final int budgetMs;

  /** Scores of the most recent batches, so POST /reco/event can record the score shown then. */
  private final Map<String, Map<Long, Double>> batches = new ConcurrentHashMap<>();

  public RecoService(
      RecoConfigService configs,
      RecoCache cache,
      RecoScorer scorer,
      RecoCards cards,
      RecoEventRepository events,
      RecoInviteRepository invites,
      ActivityRepository activities,
      SignupRepository signups,
      UserRepository users,
      UserTagRepository userTags,
      TagRepository tags,
      HeatRanking heat,
      JdbcTemplate jdbc,
      ApplicationEventPublisher publisher,
      @Value("${campusbuddy.reco.budget-ms:60}") int budgetMs) {
    this.configs = configs;
    this.cache = cache;
    this.scorer = scorer;
    this.cards = cards;
    this.events = events;
    this.invites = invites;
    this.activities = activities;
    this.signups = signups;
    this.users = users;
    this.userTags = userTags;
    this.tags = tags;
    this.heat = heat;
    this.jdbc = jdbc;
    this.publisher = publisher;
    this.budgetMs = budgetMs;
  }

  public RecoViews.ForYou forYou(long userId, String scene, String campus, int pageNum, int pageSize) {
    if (scene == null || !SCENES.contains(scene)) {
      throw ApiException.bad("scene", "scene 只能是 home 或 search");
    }
    if (campus != null && !campus.isBlank()) {
      ActivityVocabulary.campus("campus", campus);
    }
    RecoViews.Config config = configs.current();
    long started = System.nanoTime();
    List<Long> ranked;
    try {
      ranked = cache.get(userId).orElse(null);
      if (ranked == null) {
        ranked = rank(userId, campus, config);
        cache.put(userId, ranked, config.cacheTtlSec());
      }
    } catch (RecoCache.CacheFailure ex) {
      log.info("reco degraded reason=cache");
      return degraded(userId, pageSize);
    } catch (RuntimeException ex) {
      log.warn("reco degraded reason={}", ex.getClass().getName());
      return degraded(userId, pageSize);
    }
    long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
    if (elapsedMs > budgetMs) {
      // PF-02: a run over the 60 ms budget is answered from the heat list instead.
      log.info("reco degraded reason=budget elapsedMs={}", elapsedMs);
      return degraded(userId, pageSize);
    }
    int from = Math.max(0, (pageNum - 1) * pageSize);
    if (from >= ranked.size()) {
      return new RecoViews.ForYou(UUID.randomUUID().toString(), false, List.of());
    }
    int to = Math.min(ranked.size(), from + pageSize);
    List<Long> page = ranked.subList(from, to);
    List<Activity> rows = stillJoinable(cards.inOrder(page), userId);
    String batchId = UUID.randomUUID().toString();
    Map<Long, String> reasons = new LinkedHashMap<>();
    Map<Long, Double> scores = new LinkedHashMap<>();
    if (!rows.isEmpty()) {
      Map<Long, RecoScorer.Scored> scored = scorer.score(userId, rows, config.weights());
      Map<Long, String> tagNames = tagNames(rows);
      for (Activity activity : rows) {
        RecoScorer.Scored value = scored.get(activity.getId());
        if (value == null) {
          continue;
        }
        reasons.put(activity.getId(), reason(value, activity, tagNames));
        scores.put(activity.getId(), value.total());
      }
    }
    remember(batchId, scores);
    return new RecoViews.ForYou(batchId, false, cards.cards(rows, reasons));
  }

  public RecoViews.Reason reasons(long userId, long activityId) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!ActivityVocabulary.isPublic(activity.getStatus())) {
      throw ApiException.notFound();
    }
    RecoViews.Config config = configs.current();
    Map<Long, RecoScorer.Scored> scored = scorer.score(userId, List.of(activity), config.weights());
    RecoScorer.Scored value = scored.get(activityId);
    if (value == null) {
      return new RecoViews.Reason("推荐理由暂不可用", RecoViews.factors(0, 0, 0, 0, 0, 0));
    }
    return new RecoViews.Reason(reason(value, activity, tagNames(List.of(activity))), value.factors());
  }

  public RecoViews.Cards similar(long userId, long activityId, int pageSize) {
    Activity target = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!ActivityVocabulary.isPublic(target.getStatus())) {
      throw ApiException.notFound();
    }
    Set<Long> targetTags = scorer.tagsOf(List.of(activityId)).getOrDefault(activityId, Set.of());
    List<Activity> pool = heat.joinableActivities(RECALL_CAP);
    Map<Long, Set<Long>> poolTags = scorer.tagsOf(pool.stream().map(Activity::getId).toList());
    Map<Long, Integer> occupied = heat.seatCounts(pool.stream().map(Activity::getId).toList());
    List<Activity> ranked = new ArrayList<>();
    for (Activity activity : pool) {
      if (Objects.equals(activity.getId(), activityId)) {
        continue;
      }
      Set<Long> mine = poolTags.getOrDefault(activity.getId(), Set.of());
      long overlap = mine.stream().filter(targetTags::contains).count();
      boolean sameType = Objects.equals(activity.getType(), target.getType());
      if (overlap > 0 || sameType) {
        ranked.add(activity);
      }
    }
    ranked.sort(
        Comparator.<Activity>comparingLong(
                activity ->
                    -poolTags.getOrDefault(activity.getId(), Set.of()).stream()
                        .filter(targetTags::contains)
                        .count())
            .thenComparing(
                Comparator.<Activity>comparingDouble(
                        activity ->
                            heat.score(occupied.getOrDefault(activity.getId(), 0), activity.getMaxNum()))
                    .reversed())
            .thenComparing(Activity::getStartTime));
    List<Activity> slice = ranked.size() > pageSize ? ranked.subList(0, pageSize) : ranked;
    return new RecoViews.Cards(cards.cards(slice, Map.of()));
  }

  public RecoViews.Briefs candidates(long userId, long activityId) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.forbidden("只有发起人能看到匹配候选人", "activityId");
    }
    Set<Long> targetTags = scorer.tagsOf(List.of(activityId)).getOrDefault(activityId, Set.of());
    if (targetTags.isEmpty()) {
      return new RecoViews.Briefs(List.of());
    }
    List<Long> tagIds = new ArrayList<>(targetTags);
    String placeholders = String.join(",", java.util.Collections.nCopies(tagIds.size(), "?"));
    List<Long> candidateIds =
        jdbc.queryForList(
            "select user_id from t_user_tag where tag_id in (" + placeholders + ")"
                + " group by user_id order by count(*) desc",
            Long.class,
            tagIds.toArray());
    if (candidateIds.isEmpty()) {
      return new RecoViews.Briefs(List.of());
    }
    Set<Long> excluded = new HashSet<>();
    excluded.add(userId);
    for (Signup signup : signups.findByActivityIdOrderBySignupTimeAscIdAsc(activityId)) {
      excluded.add(signup.getUserId());
    }
    List<Long> shortlist = candidateIds.stream().filter(id -> !excluded.contains(id)).limit(20).toList();
    Map<Long, ActivityViews.ActorBrief> actors = cards.actors(shortlist);
    List<ActivityViews.ActorBrief> out = new ArrayList<>();
    for (Long id : shortlist) {
      ActivityViews.ActorBrief actor = actors.get(id);
      if (actor != null) {
        out.add(actor);
      }
    }
    return new RecoViews.Briefs(out);
  }

  @Transactional
  public RecoViews.Sent invite(long userId, long activityId, List<Long> userIds) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.forbidden("只有发起人能发邀请", "activityId");
    }
    if (userIds == null || userIds.isEmpty()) {
      throw ApiException.bad("userIds", "至少邀请 1 个人");
    }
    List<Long> distinct = new ArrayList<>(new LinkedHashSet<>(userIds));
    if (distinct.stream().anyMatch(Objects::isNull)) {
      throw ApiException.bad("userIds", "userIds 不合法");
    }
    LocalDateTime since = LocalDateTime.now(BeijingTime.ZONE).minusDays(1);
    long sentToday = invites.findByFromUserIdAndCreateTimeAfter(userId, since).size();
    if (sentToday + distinct.size() > INVITE_DAILY_LIMIT) {
      throw ApiException.rateLimited(3600);
    }
    Set<Long> enrolled = new HashSet<>();
    for (Signup signup : signups.findByActivityIdOrderBySignupTimeAscIdAsc(activityId)) {
      enrolled.add(signup.getUserId());
    }
    List<Long> fresh = new ArrayList<>();
    for (Long target : distinct) {
      if (enrolled.contains(target) || invites.existsByActivityIdAndToUserId(activityId, target)) {
        continue;
      }
      RecoInviteRow row = new RecoInviteRow();
      row.setActivityId(activityId);
      row.setFromUserId(userId);
      row.setToUserId(target);
      invites.save(row);
      fresh.add(target);
    }
    if (!fresh.isEmpty()) {
      // Module D turns this into a站内信; C sends nothing itself.
      publisher.publishEvent(new RecoEvents.Invited(activityId, userId, fresh));
    }
    return new RecoViews.Sent(fresh.size());
  }

  @Transactional
  public void record(long userId, RecoRequests.Event event) {
    if (event == null) {
      throw ApiException.bad("body", "缺少请求体");
    }
    if (event.eventType == null || !EVENT_TYPES.contains(event.eventType)) {
      throw ApiException.bad("eventType", "eventType 不合法");
    }
    if (event.scene == null || !SCENES.contains(event.scene)) {
      throw ApiException.bad("scene", "scene 只能是 home 或 search");
    }
    if (event.batchId == null || event.batchId.isBlank()) {
      throw ApiException.bad("batchId", "缺少 batchId");
    }
    if (event.activityId == null || event.activityId <= 0) {
      throw ApiException.bad("activityId", "activityId 不合法");
    }
    if (event.position == null || event.position < 0) {
      throw ApiException.bad("position", "position 不合法");
    }
    RecoEventRow row = new RecoEventRow();
    row.setUserId(userId);
    row.setBatchId(event.batchId.trim());
    row.setActivityId(event.activityId);
    row.setEventType(event.eventType);
    row.setPosition(event.position);
    row.setScene(event.scene);
    Map<Long, Double> batch = batches.get(event.batchId);
    row.setScore(batch == null ? null : batch.get(event.activityId));
    events.save(row);
  }

  public void refresh(long userId) {
    cache.clear(userId);
  }

  public RecoViews.Config getConfig() {
    return configs.current();
  }

  public RecoViews.Config putConfig(long operatorId, RecoRequests.Config request) {
    return configs.save(operatorId, request);
  }

  private List<Long> rank(long userId, String campus, RecoViews.Config config) {
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    Set<Long> recall = new LinkedHashSet<>();
    List<Long> userTagIds = new ArrayList<>();
    for (UserTagLink link : userTags.findByUserIdOrderBySortNoAsc(userId)) {
      userTagIds.add(link.getTagId());
    }
    if (!userTagIds.isEmpty()) {
      // Tag recall: everything sharing at least one interest with this user.
      recall.addAll(scorerTagRecall(userTagIds));
    }
    for (Activity activity : heat.joinableActivities(config.recallSize())) {
      recall.add(activity.getId());
    }
    List<Long> ids = recall.stream().limit(Math.min(RECALL_CAP, Math.max(1, config.recallSize()))).toList();
    List<Activity> candidates = new ArrayList<>();
    for (Activity activity : cards.inOrder(ids)) {
      if (campus != null && !campus.isBlank() && !campus.equals(activity.getCampus())) {
        continue;
      }
      candidates.add(activity);
    }
    List<Activity> joinable = stillJoinable(candidates, userId);
    Map<Long, RecoScorer.Scored> scored = scorer.score(userId, joinable, config.weights());
    List<Activity> ordered = new ArrayList<>(joinable);
    ordered.sort(
        Comparator.<Activity>comparingDouble(
                activity -> {
                  RecoScorer.Scored value = scored.get(activity.getId());
                  return value == null ? 0.0 : value.total();
                })
            .reversed()
            .thenComparing(Activity::getStartTime));
    List<Activity> reranked = rerank(ordered);
    return reranked.stream().limit(RESULT_SIZE).map(Activity::getId).toList();
  }

  private List<Long> scorerTagRecall(List<Long> userTagIds) {
    List<Long> byTag = jdbc.queryForList(
        "select distinct activity_id from t_activity_tag where tag_id in ("
            + String.join(",", java.util.Collections.nCopies(userTagIds.size(), "?"))
            + ")",
        Long.class,
        userTagIds.toArray());
    return byTag;
  }

  /**
   * Keeps the feed readable: no more than two activities of the same type in a row and no more than
   * two from the same publisher (FR-M5-04).
   */
  private List<Activity> rerank(List<Activity> ordered) {
    List<Activity> out = new ArrayList<>(ordered.size());
    Map<Long, Integer> perPublisher = new HashMap<>();
    String previousType = null;
    int run = 0;
    List<Activity> deferred = new ArrayList<>();
    for (Activity activity : ordered) {
      int fromPublisher = perPublisher.getOrDefault(activity.getPublisherId(), 0);
      boolean sameType = Objects.equals(activity.getType(), previousType);
      if (fromPublisher >= 2 || (sameType && run >= 2)) {
        deferred.add(activity);
        continue;
      }
      out.add(activity);
      perPublisher.merge(activity.getPublisherId(), 1, Integer::sum);
      if (sameType) {
        run++;
      } else {
        previousType = activity.getType();
        run = 1;
      }
    }
    for (Activity activity : deferred) {
      if (perPublisher.getOrDefault(activity.getPublisherId(), 0) >= 2) {
        continue;
      }
      out.add(activity);
      perPublisher.merge(activity.getPublisherId(), 1, Integer::sum);
    }
    return out;
  }

  private List<Activity> stillJoinable(List<Activity> candidates, long userId) {
    if (candidates.isEmpty()) {
      return List.of();
    }
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    Set<Long> unavailable = new HashSet<>(scorer.joinedActivities(userId).stream().map(Activity::getId).toList());
    unavailable.addAll(events.findActivityIdsByUserAndType(userId, "DISLIKE"));
    Map<Long, Integer> occupied = heat.seatCounts(candidates.stream().map(Activity::getId).toList());
    List<Activity> out = new ArrayList<>();
    for (Activity activity : candidates) {
      if (unavailable.contains(activity.getId())) {
        continue;
      }
      if (!ActivityVocabulary.isPublic(activity.getStatus())) {
        continue;
      }
      if (!now.isBefore(activity.getStartTime()) || now.isAfter(activity.getEnrollDeadline())) {
        continue;
      }
      int used = occupied.getOrDefault(activity.getId(), 0);
      if (used >= activity.getMaxNum()) {
        continue;
      }
      out.add(activity);
    }
    return out;
  }

  private RecoViews.ForYou degraded(long userId, int pageSize) {
    List<Activity> hot = heat.joinableActivities(Math.max(pageSize, 10));
    List<Activity> visible = stillJoinable(hot, userId);
    return new RecoViews.ForYou(UUID.randomUUID().toString(), true, cards.cards(visible, Map.of()));
  }

  private Map<Long, String> tagNames(List<Activity> rows) {
    Map<Long, Set<Long>> byActivity = scorer.tagsOf(rows.stream().map(Activity::getId).toList());
    Set<Long> ids = new HashSet<>();
    byActivity.values().forEach(ids::addAll);
    if (ids.isEmpty()) {
      return Map.of();
    }
    Map<Long, String> out = new HashMap<>();
    for (InterestTag tag : tags.findByIdInAndDeletedFalse(ids)) {
      out.put(tag.getId(), tag.getName());
    }
    return out;
  }

  private String reason(RecoScorer.Scored scored, Activity activity, Map<Long, String> tagNames) {
    return switch (scored.topFactor()) {
      case "tag" -> {
        String name = scored.matchedTagId() == null ? null : tagNames.get(scored.matchedTagId());
        yield name == null ? "和你的兴趣标签匹配" : "匹配你的「" + name + "」兴趣";
      }
      case "geo" -> "就在你常驻的校区";
      case "credit" -> "发起人信用良好";
      case "hot" -> "已有 " + Math.min(activity.getMaxNum(), seatsTaken(activity)) + "/" + activity.getMaxNum() + " 人报名";
      default -> "开始时间是 " + ActivityVocabulary.formatTime(activity.getStartTime());
    };
  }

  private int seatsTaken(Activity activity) {
    return Math.max(0, heat.seatCounts(List.of(activity.getId())).getOrDefault(activity.getId(), 0));
  }

  private void remember(String batchId, Map<Long, Double> scores) {
    if (batches.size() > 500) {
      batches.clear();
    }
    batches.put(batchId, scores);
  }

  /** Drops stale batches so the score map cannot grow without bound. */
  @Scheduled(fixedDelay = 600_000L)
  void evictBatches() {
    if (batches.size() > 500) {
      batches.clear();
    }
  }
}
