package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.activity.Activity;
import com.shu.campusbuddy.activity.ActivityEvents;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.activity.Signup;
import com.shu.campusbuddy.activity.SignupRepository;
import com.shu.campusbuddy.reco.RecoEvents;
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Station messages for module B's facts (FR-M6). Everything happens after commit and is wrapped in
 * its own try/catch, so a message row can never fail an enrollment, a cancellation or an audit.
 */
@Component
public class NotificationEventListener {

  private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

  private final ActivityRepository activities;
  private final SignupRepository signups;
  private final NotificationService notifications;

  public NotificationEventListener(
      ActivityRepository activities, SignupRepository signups, NotificationService notifications) {
    this.activities = activities;
    this.signups = signups;
    this.notifications = notifications;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onEnrollmentCanceled(ActivityEvents.EnrollmentCanceled event) {
    try {
      Activity activity = activities.findByIdAndDeletedFalse(event.activityId()).orElse(null);
      if (activity == null || activity.getPublisherId() == event.userId()) {
        return;
      }
      notifications.create(
          activity.getPublisherId(),
          "ENROLL_CANCELED",
          "有人取消报名",
          "你发布的活动「" + activity.getTitle() + "」有人取消报名，名额已释放。",
          activity.getId());
    } catch (RuntimeException ignored) {
      log.warn("stage=notify.cancel status=FAILED");
    }
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onEnrollmentAudited(ActivityEvents.EnrollmentAudited event) {
    try {
      Activity activity = activities.findByIdAndDeletedFalse(event.activityId()).orElse(null);
      String title = activity == null ? "该活动" : activity.getTitle();
      Long bizId = activity == null ? null : activity.getId();
      switch (event.action()) {
        case "APPROVE" ->
            notifications.create(
                event.userId(),
                "ENROLL_APPROVED",
                "报名已通过",
                "你报名的活动「" + title + "」已通过审核，请按时参加。",
                bizId);
        case "REJECT" ->
            notifications.create(
                event.userId(),
                "ENROLL_REJECTED",
                "报名被拒绝",
                "你报名的活动「" + title + "」报名未通过，可以再看看其他活动。",
                bizId);
        case "REMOVE" ->
            notifications.create(
                event.userId(),
                "ENROLL_REMOVED",
                "报名已被移除",
                "你在活动「" + title + "」的报名已被发起人移除。",
                bizId);
        default -> {
          // APPROVE / REJECT / REMOVE are the only actions module B publishes.
        }
      }
    } catch (RuntimeException ignored) {
      log.warn("stage=notify.audit status=FAILED");
    }
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onActivityOfflined(ActivityEvents.ActivityOfflined event) {
    try {
      Activity activity = activities.findByIdAndDeletedFalse(event.activityId()).orElse(null);
      if (activity == null) {
        return;
      }
      Set<Long> notified = new HashSet<>();
      for (Signup row : signups.findByActivityIdOrderBySignupTimeAscIdAsc(activity.getId())) {
        if (!ActivityVocabulary.OCCUPYING.contains(row.getStatus())
            || row.getUserId().equals(activity.getPublisherId())
            || !notified.add(row.getUserId())) {
          continue;
        }
        notifications.create(
            row.getUserId(),
            "ACTIVITY_OFFLINE",
            "活动已下架",
            "你报名的活动「" + activity.getTitle() + "」已下架，请留意后续安排。",
            activity.getId());
      }
    } catch (RuntimeException ignored) {
      log.warn("stage=notify.offline status=FAILED");
    }
  }

  /** Turns module C's deduplicated invite list into one station message per invited user. */
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onInvited(RecoEvents.Invited event) {
    try {
      if (event.userIds() == null) {
        return;
      }
      Activity activity = activities.findByIdAndDeletedFalse(event.activityId()).orElse(null);
      if (activity == null) {
        return;
      }
      Set<Long> notified = new HashSet<>();
      for (Long userId : event.userIds()) {
        if (userId == null
            || userId.equals(event.fromUserId())
            || !notified.add(userId)) {
          continue;
        }
        notifications.create(
            userId,
            "ACTIVITY_INVITE",
            "收到活动邀请",
            "「" + activity.getTitle() + "」的发起人邀请你参加这个活动，快来看看吧。",
            activity.getId());
      }
    } catch (RuntimeException ignored) {
      log.warn("stage=notify.invite status=FAILED");
    }
  }
}
