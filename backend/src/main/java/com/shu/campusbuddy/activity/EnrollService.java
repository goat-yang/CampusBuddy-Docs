package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.BeijingTime;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enrollment, cancellation, waitlist promotion, attendance and finish.
 *
 * <p>Overbooking is prevented by two independent mechanisms, matching RL-01 and FR-M4-02:
 * the activity row is locked for update before the seat count is read, and t_signup carries a
 * unique (activity_id, user_id) index so a replay can never add a second row. Redis is not
 * required for correctness; it is only a cache elsewhere (SRS 7.5).
 */
@Service
public class EnrollService {

  private final ActivityRepository activities;
  private final SignupRepository signups;
  private final ActivityService activityService;
  private final ActivityPolicy policy;
  private final ActivityAssembler assembler;
  private final ApplicationEventPublisher events;

  public EnrollService(
      ActivityRepository activities,
      SignupRepository signups,
      ActivityService activityService,
      ActivityPolicy policy,
      ActivityAssembler assembler,
      ApplicationEventPublisher events) {
    this.activities = activities;
    this.signups = signups;
    this.activityService = activityService;
    this.policy = policy;
    this.assembler = assembler;
    this.events = events;
  }

  @Transactional
  public ActivityViews.Enrolled enroll(long userId, long activityId, String applyMsg) {
    Activity activity = activities.lockById(activityId).orElseThrow(ApiException::notFound);
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    String status = activity.getStatus();
    if (!ActivityVocabulary.isPublic(status)) {
      if (ActivityVocabulary.OFFLINE.equals(status)
          || ActivityVocabulary.FINISHED.equals(status)
          || ActivityVocabulary.ONGOING.equals(status)) {
        throw ApiException.conflict(40901, "活动当前不接受报名", "status");
      }
      throw ApiException.notFound();
    }
    if (now.isAfter(activity.getEnrollDeadline())) {
      throw ApiException.conflict(40901, "报名已经截止", "enrollDeadline");
    }
    if (Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.conflict(40902, "你已发起该活动，无需报名", "activityId");
    }
    UserAccount user = activityService.requireUser(userId);
    checkCanEnroll(user);
    Signup existing = signups.findOne(activityId, userId);
    if (existing != null && !ActivityVocabulary.CANCELED.equals(existing.getStatus())
        && !ActivityVocabulary.ENROLL_REJECTED.equals(existing.getStatus())) {
      throw ApiException.conflict(40902, "你已报名该活动", "activityId");
    }
    int occupied = ActivityVocabulary.withPublisher(signups.countSeats(activityId, ActivityVocabulary.OCCUPYING));
    int remain = Math.max(0, activity.getMaxNum() - occupied);
    String next;
    if (activity.isNeedConfirm()) {
      // Waiting for the publisher's approval does not take a seat (FR-M4-01).
      next = ActivityVocabulary.APPLYING;
    } else if (remain > 0) {
      next = ActivityVocabulary.APPROVED;
    } else if (activity.isAllowWaitlist()) {
      next = ActivityVocabulary.WAITLIST;
    } else {
      throw ApiException.conflict(40903, "活动已满员", "remainCount");
    }
    checkConflict(userId, activity);
    Signup row = existing == null ? new Signup() : existing;
    row.setActivityId(activityId);
    row.setUserId(userId);
    row.setStatus(next);
    row.setApplyMsg(ActivityService.optionalText(applyMsg, "applyMsg", 200));
    row.setSignupTime(now);
    row.setSettleTime(null);
    row.setSigned(false);
    Signup saved = signups.save(row);
    int usedNow = ActivityVocabulary.withPublisher(signups.countSeats(activityId, ActivityVocabulary.OCCUPYING));
    return new ActivityViews.Enrolled(
        saved.getId(), saved.getStatus(), Math.max(0, activity.getMaxNum() - usedNow));
  }

  @Transactional
  public ActivityViews.Canceled cancel(long userId, long activityId) {
    Activity activity = activities.lockById(activityId).orElseThrow(ApiException::notFound);
    Signup row = signups.findOne(activityId, userId);
    if (row == null) {
      throw ApiException.notFound();
    }
    String status = row.getStatus();
    boolean cancellable =
        ActivityVocabulary.APPLYING.equals(status)
            || ActivityVocabulary.APPROVED.equals(status)
            || ActivityVocabulary.WAITLIST.equals(status);
    if (!cancellable) {
      throw ApiException.conflict(40901, "当前报名状态不能取消", "status");
    }
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    boolean heldSeat = ActivityVocabulary.OCCUPYING.contains(status);
    boolean late = heldSeat && now.isAfter(activity.getStartTime().minusMinutes(policy.getLateCancelMinutes()));
    row.setStatus(ActivityVocabulary.CANCELED);
    signups.save(row);
    Long promoted = null;
    if (heldSeat) {
      promoted = promote(activity, now);
    }
    int occupied = ActivityVocabulary.withPublisher(signups.countSeats(activityId, ActivityVocabulary.OCCUPYING));
    events.publishEvent(new ActivityEvents.EnrollmentCanceled(activityId, userId, late, promoted));
    return new ActivityViews.Canceled(Math.max(0, activity.getMaxNum() - occupied), promoted);
  }

  public ActivityViews.Page listEnrollments(long userId, String role, long activityId, int pageNum, int pageSize) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    boolean admin = "ADMIN".equals(role) || "SUPER".equals(role);
    if (!admin && !Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.forbidden("只有发起人能看到名单", "activityId");
    }
    List<Signup> rows = signups.findByActivityIdOrderBySignupTimeAscIdAsc(activityId);
    Map<Long, ActivityViews.ActorBrief> actors =
        assembler.actors(rows.stream().map(Signup::getUserId).toList());
    List<ActivityViews.Enrollment> views = new ArrayList<>();
    for (Signup row : rows) {
      ActivityViews.ActorBrief actor = actors.get(row.getUserId());
      if (actor == null) {
        continue;
      }
      views.add(
          new ActivityViews.Enrollment(
              row.getId(),
              row.getActivityId(),
              actor,
              row.getStatus(),
              row.getApplyMsg(),
              ActivityVocabulary.formatTime(row.getSignupTime())));
    }
    int from = Math.min(views.size(), Math.max(0, (pageNum - 1) * pageSize));
    int to = Math.min(views.size(), from + pageSize);
    return new ActivityViews.Page(views.size(), views.subList(from, to));
  }

  @Transactional
  public ActivityViews.Enrollment audit(long userId, long enrollmentId, String action, String reason) {
    Signup row = signups.findById(enrollmentId).orElseThrow(ApiException::notFound);
    Activity activity = activities.lockById(row.getActivityId()).orElseThrow(ApiException::notFound);
    if (!Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.notFound();
    }
    if (action == null) {
      throw ApiException.bad("action", "缺少 action");
    }
    String status = row.getStatus();
    switch (action) {
      case "APPROVE" -> {
        if (!ActivityVocabulary.APPLYING.equals(status)) {
          throw ApiException.conflict(40901, "只有待确认的报名可以通过", "status");
        }
        int occupied = ActivityVocabulary.withPublisher(signups.countSeats(activity.getId(), ActivityVocabulary.OCCUPYING));
        if (occupied >= activity.getMaxNum()) {
          throw ApiException.conflict(40903, "活动已满员", "remainCount");
        }
        row.setStatus(ActivityVocabulary.APPROVED);
      }
      case "REJECT" -> {
        if (!ActivityVocabulary.APPLYING.equals(status)) {
          throw ApiException.conflict(40901, "只有待确认的报名可以拒绝", "status");
        }
        row.setStatus(ActivityVocabulary.ENROLL_REJECTED);
      }
      case "REMOVE" -> {
        if (!ActivityVocabulary.APPROVED.equals(status) && !ActivityVocabulary.WAITLIST.equals(status)) {
          throw ApiException.conflict(40901, "当前报名状态不能移除", "status");
        }
        row.setStatus(ActivityVocabulary.CANCELED);
      }
      default -> throw ApiException.bad("action", "action 只能是 APPROVE、REJECT 或 REMOVE");
    }
    Signup saved = signups.save(row);
    events.publishEvent(
        new ActivityEvents.EnrollmentAudited(saved.getId(), activity.getId(), saved.getUserId(), action));
    ActivityViews.ActorBrief actor = assembler.actors(List.of(saved.getUserId())).get(saved.getUserId());
    return new ActivityViews.Enrollment(
        saved.getId(),
        saved.getActivityId(),
        actor,
        saved.getStatus(),
        saved.getApplyMsg(),
        ActivityVocabulary.formatTime(saved.getSignupTime()));
  }

  @Transactional
  public boolean sign(long userId, long activityId, String token) {
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    Signup row = signups.findOne(activityId, userId);
    if (row == null || !ActivityVocabulary.OCCUPYING.contains(row.getStatus())) {
      throw ApiException.bad("activityId", "你没有该活动的有效报名");
    }
    String code = activity.getSignCode();
    if (token == null || token.isBlank() || code == null || !code.equals(token.trim())) {
      throw ApiException.conflict(40901, "签到码不正确", "token");
    }
    row.setSigned(true);
    signups.save(row);
    return true;
  }

  /**
   * Marks attendance and closes the activity. A name that is not in the request stays UNSETTLED:
   * it gains no credit and loses none (FR-M4-07). The request is never read as "everyone present".
   */
  @Transactional
  public ActivityViews.Finished finish(long userId, long activityId, List<ActivityRequests.Record> records) {
    Activity activity = activities.lockById(activityId).orElseThrow(ApiException::notFound);
    if (!Objects.equals(activity.getPublisherId(), userId)) {
      throw ApiException.forbidden("只有发起人能结束活动", "activityId");
    }
    String status = activity.getStatus();
    if (ActivityVocabulary.FINISHED.equals(status)) {
      throw ApiException.conflict(40901, "活动已经结束", "status");
    }
    if (ActivityVocabulary.OFFLINE.equals(status) || ActivityVocabulary.DRAFT.equals(status)
        || ActivityVocabulary.PENDING.equals(status) || ActivityVocabulary.REJECTED.equals(status)) {
      throw ApiException.conflict(40901, "活动当前状态不能结束", "status");
    }
    if (records == null || records.isEmpty()) {
      throw ApiException.bad("records", "至少给出一条到场记录");
    }
    List<Signup> all = signups.findByActivityIdOrderBySignupTimeAscIdAsc(activityId);
    Map<Long, Signup> byUser = new HashMap<>();
    for (Signup row : all) {
      byUser.put(row.getUserId(), row);
    }
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    List<ActivityEvents.Marked> marked = new ArrayList<>();
    for (ActivityRequests.Record record : records) {
      if (record == null || record.userId == null || record.present == null) {
        throw ApiException.bad("records", "records 每项都要有 userId 与 present");
      }
      Signup row = byUser.get(record.userId);
      if (row == null || !ActivityVocabulary.OCCUPYING.contains(row.getStatus())) {
        throw ApiException.bad("records", "报名不存在：" + record.userId);
      }
      row.setStatus(record.present ? ActivityVocabulary.DONE : ActivityVocabulary.NOSHOW);
      row.setSettleTime(now);
      signups.save(row);
      marked.add(new ActivityEvents.Marked(record.userId, record.present));
    }
    int unsettled = 0;
    for (Signup row : all) {
      if (ActivityVocabulary.APPROVED.equals(row.getStatus())) {
        // Omitted people are not treated as present; they stay UNSETTLED (FR-M4-07).
        row.setStatus(ActivityVocabulary.UNSETTLED);
        row.setSettleTime(now);
        signups.save(row);
      }
      if (ActivityVocabulary.UNSETTLED.equals(row.getStatus())) {
        unsettled++;
      }
    }
    activity.setStatus(ActivityVocabulary.FINISHED);
    activities.save(activity);
    events.publishEvent(new ActivityEvents.ActivityFinished(activityId, userId, marked));
    return new ActivityViews.Finished(marked.size(), unsettled);
  }

  private Long promote(Activity activity, LocalDateTime now) {
    List<Signup> waiting = signups.findByActivityIdAndStatus(activity.getId(), ActivityVocabulary.WAITLIST);
    for (Signup candidate : waiting) {
      int occupied = ActivityVocabulary.withPublisher(signups.countSeats(activity.getId(), ActivityVocabulary.OCCUPYING));
      if (occupied >= activity.getMaxNum()) {
        return null;
      }
      candidate.setStatus(ActivityVocabulary.APPROVED);
      candidate.setSignupTime(now);
      signups.save(candidate);
      return candidate.getUserId();
    }
    return null;
  }

  private void checkConflict(long userId, Activity target) {
    List<Signup> others = signups.findOccupying(userId, ActivityVocabulary.OCCUPYING, target.getId());
    if (others.isEmpty()) {
      return;
    }
    Map<Long, Activity> byId = new HashMap<>();
    for (Activity activity : activities.findByIdInAndDeletedFalse(others.stream().map(Signup::getActivityId).toList())) {
      byId.put(activity.getId(), activity);
    }
    for (Signup other : others) {
      Activity activity = byId.get(other.getActivityId());
      if (activity == null || !ActivityVocabulary.LIVE_STATUSES.contains(activity.getStatus())) {
        continue;
      }
      long minutes =
          Math.abs(Duration.between(activity.getStartTime(), target.getStartTime()).toMinutes());
      if (minutes < policy.getConflictMinutes()) {
        throw ApiException.conflict(
            40904,
            "时间冲突：" + activity.getTitle() + " " + ActivityVocabulary.formatTime(activity.getStartTime()),
            "startTime");
      }
    }
  }

  private void checkCanEnroll(UserAccount user) {
    String status = user.getAccountStatus();
    if ("BANNED_ALL".equals(status) || "BANNED_ENROLL".equals(status)) {
      throw ApiException.forbidden("账号已被限制报名", "accountStatus");
    }
    policy.checkCanEnroll(user.getCreditScore());
  }
}
