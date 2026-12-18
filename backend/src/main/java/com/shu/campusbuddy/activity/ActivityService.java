package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.InterestTag;
import com.shu.campusbuddy.auth.TagRepository;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.BeijingTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Activity publishing, editing, takedown, listing and favorites. Enrolling lives in EnrollService. */
@Service
public class ActivityService {

  private static final int CANDIDATE_CAP = 500;
  private static final int IMAGE_LIMIT = 3;

  private final ActivityRepository activities;
  private final ActivityTagRepository activityTags;
  private final ActivityImageRepository images;
  private final SignupRepository signups;
  private final FavoriteRepository favorites;
  private final TagRepository tags;
  private final UserRepository users;
  private final ActivityPolicy policy;
  private final ActivityAssembler assembler;
  private final HeatRanking heat;
  private final ObjectProvider<SensitiveGate> sensitive;
  private final ApplicationEventPublisher events;
  private final BrowseHistory browseHistory;

  public ActivityService(
      ActivityRepository activities,
      ActivityTagRepository activityTags,
      ActivityImageRepository images,
      SignupRepository signups,
      FavoriteRepository favorites,
      TagRepository tags,
      UserRepository users,
      ActivityPolicy policy,
      ActivityAssembler assembler,
      HeatRanking heat,
      ObjectProvider<SensitiveGate> sensitive,
      ApplicationEventPublisher events,
      BrowseHistory browseHistory) {
    this.activities = activities;
    this.activityTags = activityTags;
    this.images = images;
    this.signups = signups;
    this.favorites = favorites;
    this.tags = tags;
    this.users = users;
    this.policy = policy;
    this.assembler = assembler;
    this.heat = heat;
    this.sensitive = sensitive;
    this.events = events;
    this.browseHistory = browseHistory;
  }

  /** Filters of GET /activities. Empty strings and negative numbers mean "not set". */
  public record ListQuery(
      String type,
      String tag,
      String campus,
      String keyword,
      String timeRange,
      String startFrom,
      String startTo,
      Integer minCredit,
      String sort,
      int pageNum,
      int pageSize,
      Boolean onlyOpen) {}

  @Transactional
  public ActivityViews.Created create(long userId, ActivityRequests.Write request) {
    UserAccount user = requireUser(userId);
    checkPublishAllowed(user);
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    LocalDate today = now.toLocalDate();
    String requested = status(request.status);
    if (!ActivityVocabulary.DRAFT.equals(requested)) {
      long published =
          activities.countPublishedBetween(userId, today.atStartOfDay(), today.plusDays(1).atStartOfDay());
      policy.checkDailyPublish(published, "CLUB".equals(user.getRole()));
    }
    Activity activity = new Activity();
    activity.setPublisherId(userId);
    activity.setStatus(requested);
    apply(activity, request, now, true);
    activity.setSignCode(signCode());
    Activity saved = activities.save(activity);
    replaceTags(saved.getId(), request.tagIds);
    replaceImages(saved.getId(), request.imageUrls);
    return new ActivityViews.Created(saved.getId(), saved.getStatus());
  }

  @Transactional
  public ActivityViews.Detail update(long userId, long activityId, ActivityRequests.Write request) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.notFound();
    }
    String current = activity.getStatus();
    // A rejected activity can be fixed and resubmitted (docs/11 state diagram: REJECTED -> DRAFT),
    // so it needs the same full edit as a draft or a pending one.
    boolean fullEdit =
        ActivityVocabulary.DRAFT.equals(current)
            || ActivityVocabulary.PENDING.equals(current)
            || ActivityVocabulary.REJECTED.equals(current);
    if (!fullEdit && !ActivityVocabulary.SIGNUP.equals(current) && !ActivityVocabulary.GROUPED.equals(current)) {
      throw ApiException.conflict(40901, "当前状态不允许编辑", "status");
    }
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    if (fullEdit) {
      apply(activity, request, now, true);
      // Resubmitting clears the previous rejection note; the audit queue sees the new body.
      activity.setRejectReason(null);
      activity.setAuditAdminId(null);
      activity.setAuditTime(null);
      replaceTags(activity.getId(), request.tagIds);
      replaceImages(activity.getId(), request.imageUrls);
    } else {
      // Signed-up or grouped activities only allow the free-text additions (FR-M2-06).
      String description = requiredText(request.description, "description", 2000);
      String placeNote = optionalText(request.placeNote, "placeNote", 80);
      gate("description", description);
      gate("placeNote", placeNote);
      activity.setDescription(description);
      activity.setPlaceNote(placeNote);
    }
    return assembler.detail(activities.save(activity), userId);
  }

  @Transactional
  public ActivityViews.StatusChange offline(long userId, String role, long activityId, String reason) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    boolean admin = "ADMIN".equals(role);
    if (!admin && !Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.notFound();
    }
    String status = activity.getStatus();
    if (ActivityVocabulary.OFFLINE.equals(status)) {
      throw ApiException.conflict(40901, "活动已经下架", "status");
    }
    if (ActivityVocabulary.FINISHED.equals(status) || ActivityVocabulary.ONGOING.equals(status)) {
      throw ApiException.conflict(40901, "活动已开始或已结束，不能下架", "status");
    }
    activity.setStatus(ActivityVocabulary.OFFLINE);
    activity.setOfflineReason(optionalText(reason, "reason", 200));
    Activity saved = activities.save(activity);
    events.publishEvent(new ActivityEvents.ActivityOfflined(saved.getId(), saved.getPublisherId()));
    return new ActivityViews.StatusChange(saved.getId(), saved.getStatus());
  }

  public ActivityViews.Detail detail(long viewerId, String role, long activityId) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    boolean owner = Objects.equals(activity.getPublisherId(), viewerId);
    boolean admin = "ADMIN".equals(role);
    if (!ActivityVocabulary.isPublic(activity.getStatus()) && !owner && !admin) {
      // Offlined, rejected, draft and pending activities must not leak (FR-M2-07, FR-M1-07).
      throw ApiException.notFound();
    }
    if (viewerId > 0 && ActivityVocabulary.isPublic(activity.getStatus())) {
      try {
        browseHistory.record(viewerId, activityId);
      } catch (RuntimeException ignored) {
        // 足迹写失败不能挡住详情。
      }
    }
    return assembler.detail(activity, viewerId > 0 ? viewerId : null);
  }

  @Transactional
  public boolean requestPin(long userId, long activityId) {
    UserAccount user = requireUser(userId);
    if (!"CLUB".equals(user.getRole())) {
      throw ApiException.forbidden("只有社团账号可以申请置顶", "role");
    }
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.notFound();
    }
    activity.setPinRequested(true);
    activities.save(activity);
    return true;
  }

  @Transactional
  public boolean deleteDraft(long userId, long activityId) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.notFound();
    }
    if (!ActivityVocabulary.DRAFT.equals(activity.getStatus())
        && !ActivityVocabulary.REJECTED.equals(activity.getStatus())) {
      throw ApiException.conflict(40901, "只有草稿或已驳回的活动可以删除", "status");
    }
    activity.setDeleted(true);
    activities.save(activity);
    return true;
  }

  public ActivityViews.Page list(ListQuery query, long viewerId) {
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    String type = query.type() == null ? "" : ActivityVocabulary.type("type", query.type());
    String tag = query.tag() == null || query.tag().isBlank() ? "" : query.tag().trim();
    String campus = resolveCampus(query.campus(), viewerId);
    String keyword = query.keyword() == null ? "" : query.keyword().trim();
    if (keyword.length() > 40) {
      throw ApiException.bad("keyword", "keyword 过长");
    }
    String keywordLike = keyword.isEmpty() ? "" : "%" + keyword.toLowerCase() + "%";
    int minCredit = query.minCredit() == null ? -1 : query.minCredit();
    if (minCredit > 100) {
      throw ApiException.bad("minCredit", "minCredit 不合法");
    }
    LocalDateTime from = LocalDate.of(1970, 1, 1).atStartOfDay();
    LocalDateTime to = LocalDate.of(2999, 12, 31).atTime(23, 59, 59);
    String range = query.timeRange() == null ? "" : query.timeRange();
    if (!range.isEmpty()) {
      switch (range) {
        case "tonight" -> {
          from = now.toLocalDate().atStartOfDay();
          to = now.toLocalDate().atTime(23, 59, 59);
        }
        case "tomorrow" -> {
          from = now.toLocalDate().plusDays(1).atStartOfDay();
          to = now.toLocalDate().plusDays(1).atTime(23, 59, 59);
        }
        case "week" -> {
          from = now;
          to = now.plusDays(7);
        }
        case "custom" -> {
          from = ActivityVocabulary.parseTime("startFrom", query.startFrom());
          to = query.startTo() == null || query.startTo().isBlank()
              ? LocalDate.of(2999, 12, 31).atTime(23, 59, 59)
              : ActivityVocabulary.parseTime("startTo", query.startTo());
          if (to.isBefore(from)) {
            throw ApiException.bad("startTo", "startTo 不能早于 startFrom");
          }
        }
        default -> throw ApiException.bad("timeRange", "timeRange 不合法");
      }
    }
    String sort = query.sort() == null || query.sort().isBlank() ? "time" : query.sort();
    if (!ActivityVocabulary.SORTS.contains(sort)) {
      throw ApiException.bad("sort", "sort 不合法");
    }
    boolean onlyOpen = Boolean.TRUE.equals(query.onlyOpen());
    long total =
        activities.countSearch(
            ActivityVocabulary.PUBLIC_STATUSES, now, type, campus, from, to, keyword, keywordLike, tag, minCredit);
    List<Activity> rows;
    if ("time".equals(sort) && !onlyOpen) {
      rows = activities.search(
          ActivityVocabulary.PUBLIC_STATUSES,
          now,
          type,
          campus,
          from,
          to,
          keyword,
          keywordLike,
          tag,
          minCredit,
          PageRequest.of(Math.max(0, query.pageNum() - 1), query.pageSize()));
    } else {
      List<Activity> all = activities.search(
          ActivityVocabulary.PUBLIC_STATUSES,
          now,
          type,
          campus,
          from,
          to,
          keyword,
          keywordLike,
          tag,
          minCredit,
          PageRequest.of(0, CANDIDATE_CAP));
      Map<Long, ActivityViews.ActorBrief> actors =
          assembler.actors(all.stream().map(Activity::getPublisherId).toList());
      Map<Long, Integer> occupied = assembler.seatCounts(all.stream().map(Activity::getId).toList());
      if (onlyOpen) {
        all = new ArrayList<>(all);
        all.removeIf(activity -> activity.getMaxNum() - occupied.getOrDefault(activity.getId(), 1) <= 0);
        total = all.size();
      }
      sortRows(all, sort, actors, occupied, viewerId);
      int fromIndex = Math.min(all.size(), Math.max(0, (query.pageNum() - 1) * query.pageSize()));
      int toIndex = Math.min(all.size(), fromIndex + query.pageSize());
      rows = all.subList(fromIndex, toIndex);
    }
    return new ActivityViews.Page(total, assembler.cards(rows));
  }

  public ActivityViews.ListOnly hot(int pageSize) {
    return new ActivityViews.ListOnly(heat.hotCards(pageSize));
  }

  public ActivityViews.Page myActivities(long userId, String role, int pageNum, int pageSize) {
    if (role == null || (!"published".equals(role) && !"enrolled".equals(role))) {
      throw ApiException.bad("role", "role 只能是 published 或 enrolled");
    }
    if ("published".equals(role)) {
      long total = activities.countMine(userId);
      List<Activity> rows =
          activities.findMine(userId, PageRequest.of(Math.max(0, pageNum - 1), pageSize));
      return new ActivityViews.Page(total, assembler.cards(rows));
    }
    List<Signup> mine = signups.findByUserIdOrderBySignupTimeDesc(userId);
    List<Long> ids = new ArrayList<>();
    for (Signup row : mine) {
      if (ActivityVocabulary.OCCUPYING.contains(row.getStatus()) || ActivityVocabulary.APPLYING.equals(row.getStatus())) {
        ids.add(row.getActivityId());
      }
    }
    if (ids.isEmpty()) {
      return new ActivityViews.Page(0, List.of());
    }
    Map<Long, Activity> byId = new HashMap<>();
    for (Activity activity : activities.findByIdInAndDeletedFalse(ids)) {
      byId.put(activity.getId(), activity);
    }
    List<Activity> ordered = new ArrayList<>();
    ids.forEach(id -> {
      Activity activity = byId.get(id);
      if (activity != null) {
        ordered.add(activity);
      }
    });
    int fromIndex = Math.min(ordered.size(), Math.max(0, (pageNum - 1) * pageSize));
    int toIndex = Math.min(ordered.size(), fromIndex + pageSize);
    return new ActivityViews.Page(ordered.size(), assembler.cards(ordered.subList(fromIndex, toIndex)));
  }

  @Transactional
  public boolean favorite(long userId, long activityId) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!ActivityVocabulary.isPublic(activity.getStatus())) {
      throw ApiException.notFound();
    }
    if (favorites.existsByUserIdAndActivityId(userId, activityId)) {
      return true;
    }
    Favorite row = new Favorite();
    row.setUserId(userId);
    row.setActivityId(activityId);
    favorites.save(row);
    return true;
  }

  public ActivityViews.Page favorites(long userId, int pageNum, int pageSize) {
    List<Favorite> rows = favorites.findByUserIdOrderByCreateTimeDesc(userId);
    if (rows.isEmpty()) {
      return new ActivityViews.Page(0, List.of());
    }
    List<Long> ids = rows.stream().map(Favorite::getActivityId).toList();
    Map<Long, Activity> byId = new HashMap<>();
    for (Activity activity : activities.findByIdInAndDeletedFalse(ids)) {
      byId.put(activity.getId(), activity);
    }
    List<Activity> ordered = new ArrayList<>();
    ids.forEach(id -> {
      Activity activity = byId.get(id);
      if (activity != null) {
        ordered.add(activity);
      }
    });
    int fromIndex = Math.min(ordered.size(), Math.max(0, (pageNum - 1) * pageSize));
    int toIndex = Math.min(ordered.size(), fromIndex + pageSize);
    return new ActivityViews.Page(ordered.size(), assembler.cards(ordered.subList(fromIndex, toIndex)));
  }

  /** Shared by EnrollService so both paths agree on what a live activity is. */
  Activity requireVisible(long activityId) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!ActivityVocabulary.isPublic(activity.getStatus())) {
      throw ApiException.notFound();
    }
    return activity;
  }

  UserAccount requireUser(long userId) {
    return users.findById(userId).filter(row -> !row.isDeleted()).orElseThrow(ApiException::notFound);
  }

  void checkPublishAllowed(UserAccount user) {
    String status = user.getAccountStatus();
    if ("BANNED_ALL".equals(status) || "BANNED_PUBLISH".equals(status)) {
      throw ApiException.forbidden("账号已被限制发布活动", "accountStatus");
    }
    policy.checkCanPublish(user.getCreditScore());
  }

  private void sortRows(
      List<Activity> rows,
      String sort,
      Map<Long, ActivityViews.ActorBrief> actors,
      Map<Long, Integer> occupied,
      long viewerId) {
    String viewerCampus = users.findById(viewerId).map(UserAccount::getCampus).orElse(null);
    Comparator<Activity> byStart = Comparator.comparing(Activity::getStartTime);
    switch (sort) {
      case "hot" -> rows.sort(
          Comparator.<Activity>comparingDouble(
                  activity -> heat.score(occupied.getOrDefault(activity.getId(), 0), activity.getMaxNum()))
              .reversed()
              .thenComparing(byStart));
      case "credit" -> rows.sort(
          Comparator.<Activity>comparingInt(
                  activity -> {
                    ActivityViews.ActorBrief actor = actors.get(activity.getPublisherId());
                    return actor == null ? 0 : actor.creditScore();
                  })
              .reversed()
              .thenComparing(byStart));
      case "distance" -> rows.sort(
          Comparator.<Activity>comparingInt(
                  activity -> Objects.equals(activity.getCampus(), viewerCampus) ? 0 : 1)
              .thenComparing(byStart));
      default -> rows.sort(byStart);
    }
  }

  private String resolveCampus(String requested, long viewerId) {
    if (requested != null && "ALL".equalsIgnoreCase(requested.trim())) {
      return "";
    }
    if (requested != null && !requested.isBlank()) {
      return ActivityVocabulary.campus("campus", requested);
    }
    if (viewerId <= 0) {
      return "";
    }
    // FR-M3-04: with no campus filter the caller's home campus applies, so the default list
    // does not mix campuses (FR-M2-03). Users without a home campus see every campus.
    String home = users.findById(viewerId).map(UserAccount::getCampus).orElse(null);
    return home == null || home.isBlank() ? "" : home;
  }

  private void apply(Activity activity, ActivityRequests.Write request, LocalDateTime now, boolean enforceWindow) {
    String status = status(request.status);
    activity.setStatus(status);
    String title = requiredText(request.title, "title", 40);
    if (title.codePointCount(0, title.length()) < 2) {
      throw ApiException.bad("title", "title 至少 2 个字");
    }
    gate("title", title);
    activity.setTitle(title);
    activity.setType(ActivityVocabulary.type("type", request.type));
    String description = requiredText(request.description, "description", 2000);
    String place = requiredText(request.place, "place", 40);
    String placeNote = optionalText(request.placeNote, "placeNote", 80);
    gate("description", description);
    gate("place", place);
    gate("placeNote", placeNote);
    activity.setDescription(description);
    activity.setCampus(ActivityVocabulary.campus("campus", request.campus));
    activity.setPlace(place);
    activity.setPlaceNote(placeNote);
    LocalDateTime start = ActivityVocabulary.parseTime("startTime", request.startTime);
    LocalDateTime end = ActivityVocabulary.parseTime("endTime", request.endTime);
    LocalDateTime deadline = ActivityVocabulary.parseTime("enrollDeadline", request.enrollDeadline);
    if (enforceWindow && start.isBefore(now.plusMinutes(30))) {
      throw ApiException.bad("startTime", "开始时间至少要在 30 分钟以后");
    }
    if (!end.isAfter(start)) {
      throw ApiException.bad("endTime", "结束时间必须晚于开始时间");
    }
    if (deadline.isAfter(start)) {
      throw ApiException.bad("enrollDeadline", "报名截止不能晚于开始时间");
    }
    activity.setStartTime(start);
    activity.setEndTime(end);
    activity.setEnrollDeadline(deadline);
    if (request.maxNum == null) {
      throw ApiException.bad("maxNum", "缺少 maxNum");
    }
    int max = request.maxNum;
    if (max < 2 || max > 20) {
      throw ApiException.bad("maxNum", "人数上限需要在 2 到 20 之间");
    }
    int min = request.minNum == null ? max : request.minNum;
    if (min < 2 || min > max) {
      throw ApiException.bad("minNum", "人数下限需要在 2 到上限之间");
    }
    activity.setMinNum(min);
    activity.setMaxNum(max);
    activity.setNeedConfirm(Boolean.TRUE.equals(request.needConfirm));
    if (request.allowWaitlist != null) {
      activity.setAllowWaitlist(request.allowWaitlist);
    }
    List<String> urls = request.imageUrls == null ? List.of() : request.imageUrls;
    if (urls.size() > IMAGE_LIMIT) {
      throw ApiException.bad("imageUrls", "最多 3 张封面");
    }
    activity.setCover(urls.isEmpty() ? null : urls.get(0));
  }

  private void replaceTags(Long activityId, List<Long> tagIds) {
    if (tagIds == null || tagIds.isEmpty()) {
      throw ApiException.bad("tagIds", "至少绑定 1 个标签");
    }
    if (tagIds.size() > 5) {
      throw ApiException.bad("tagIds", "最多绑定 5 个标签");
    }
    List<Long> distinct = new ArrayList<>(new LinkedHashSet<>(tagIds));
    if (distinct.size() != tagIds.size() || distinct.stream().anyMatch(Objects::isNull)) {
      throw ApiException.bad("tagIds", "标签不能重复");
    }
    Set<Long> found =
        tags.findByIdInAndDeletedFalse(distinct).stream().map(InterestTag::getId).collect(java.util.stream.Collectors.toSet());
    if (found.size() != distinct.size()) {
      throw ApiException.bad("tagIds", "包含不存在的标签");
    }
    activityTags.deleteByActivityId(activityId);
    int sort = 0;
    for (Long tagId : distinct) {
      ActivityTagLink link = new ActivityTagLink();
      link.setActivityId(activityId);
      link.setTagId(tagId);
      link.setSortNo(sort++);
      activityTags.save(link);
    }
  }

  private void replaceImages(Long activityId, List<String> urls) {
    images.deleteByActivityId(activityId);
    if (urls == null) {
      return;
    }
    int sort = 0;
    for (String url : urls) {
      if (url == null || url.isBlank()) {
        continue;
      }
      ActivityImage image = new ActivityImage();
      image.setActivityId(activityId);
      image.setUrl(url.trim());
      image.setSortNo(sort++);
      images.save(image);
    }
  }

  private void gate(String field, String... texts) {
    SensitiveGate gate = sensitive.getIfAvailable();
    if (gate != null) {
      gate.check(field, texts);
    }
  }

  private static String status(String value) {
    String resolved = value == null || value.isBlank() ? ActivityVocabulary.PENDING : value;
    if (!ActivityVocabulary.WRITABLE_STATUSES.contains(resolved)) {
      throw ApiException.bad("status", "status 只能是 DRAFT 或 PENDING");
    }
    return resolved;
  }

  private static String signCode() {
    return String.format("%06d", java.util.concurrent.ThreadLocalRandom.current().nextInt(1_000_000));
  }

  static String requiredText(String value, String field, int max) {
    if (value == null || value.trim().isEmpty()) {
      throw ApiException.bad(field, "缺少 " + field);
    }
    String trimmed = value.trim();
    if (trimmed.codePointCount(0, trimmed.length()) > max) {
      throw ApiException.bad(field, field + " 过长");
    }
    return trimmed;
  }

  static String optionalText(String value, String field, int max) {
    if (value == null || value.trim().isEmpty()) {
      return null;
    }
    String trimmed = value.trim();
    if (trimmed.codePointCount(0, trimmed.length()) > max) {
      throw ApiException.bad(field, field + " 过长");
    }
    return trimmed;
  }

  static Optional<Activity> find(List<Activity> rows) {
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
  }
}
