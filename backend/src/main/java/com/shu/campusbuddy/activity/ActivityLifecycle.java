package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static com.shu.campusbuddy.activity.ActivityAccess.*;
import static com.shu.campusbuddy.activity.ActivityModel.*;

@Service
public class ActivityLifecycle {
  private final ActivityMapper activities;
  private final SignupMapper signups;
  private final SeatReservations seats;
  private final ActivityValidator validator;
  private final ApplicationEventPublisher events;

  ActivityLifecycle(ActivityMapper activities, SignupMapper signups, SeatReservations seats,
                    ActivityValidator validator, ApplicationEventPublisher events) {
    this.activities = activities;
    this.signups = signups;
    this.seats = seats;
    this.validator = validator;
    this.events = events;
  }

  /** Entry point for D's admin audit controller. The caller must have an authenticated admin context. */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public String auditPublication(long id, boolean pass) {
    var actor = current();
    if (!admin(actor)) {
      throw ApiException.forbidden("仅管理员可以审核活动", null);
    }
    Activity a = get(id, true);
    LocalDateTime now = validator.now();
    if (a.status() != Status.PENDING) {
      throw state("只有待审核活动可以审核");
    }
    if (!pass) {
      transition(a, Status.REJECTED, actor.id(), "AUDIT_REJECT", now);
      return Status.REJECTED.name();
    }
    if (!now.isBefore(a.deadline())) {
      throw state("报名已截止，不能通过审核");
    }
    var account = activities.account(a.publisherId(), true).orElseThrow(ApiException::notFound);
    if (!allowed(account, true)) {
      throw ApiException.forbidden("发起人当前不允许发布活动", null);
    }
    verifyClash(a, a.publisherId());
    takeSeat(a, now);
    Signup signup = signups.create(id, a.publisherId(), SignupStatus.APPROVED, "", now);
    activities.transition(id, signup.id(), actor.id(), null, SignupStatus.APPROVED, "PUBLISHER", now);
    transition(a, Status.SIGNUP, actor.id(), "AUDIT_PASS", now);
    refreshHot(id, now);
    return Status.SIGNUP.name();
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void advance(long id) {
    var existing = activities.activity(id, true);
    if (existing.isEmpty()) {
      return;
    }
    Activity a = existing.get();
    LocalDateTime now = validator.now();
    if (a.status() == Status.SIGNUP && !now.isBefore(a.deadline())) {
      offline(a, null, "DEADLINE_WITHOUT_GROUP", now);
    } else if (a.status() == Status.GROUPED && !now.isBefore(a.start())) {
      transition(a, Status.ONGOING, null, "START", now);
      if (!now.isBefore(a.end())) {
        finishAutomatically(get(id, true), now);
      }
    } else if (a.status() == Status.ONGOING && !now.isBefore(a.end())) {
      finishAutomatically(a, now);
    }
  }

  Activity get(long id, boolean lock) {
    return activities.activity(id, lock).orElseThrow(ApiException::notFound);
  }

  void offline(Activity a, Long actor, String reason, LocalDateTime now) {
    transition(a, Status.OFFLINE, actor, reason.length() > 200 ? reason.substring(0, 200) : reason, now);
    var cancel = signups.inStates(a.id(), List.of(SignupStatus.APPLYING, SignupStatus.APPROVED, SignupStatus.WAITLIST));
    for (Signup signup : cancel) {
      changeSignup(a, signup, SignupStatus.CANCELED, actor, "ACTIVITY_OFFLINE", now);
    }
    if (a.enrollNum() > 0 && activities.changeCount(a.id(), -a.enrollNum(), now) != 1) {
      throw ApiException.system("活动人数状态不一致");
    }
    emit(ActivityEvent.Kind.OFFLINE, a, null, now);
    refreshHot(a.id(), now);
  }

  void takeSeat(Activity a, LocalDateTime now) {
    if (a.remain() < 1) {
      throw ApiException.conflict(40903, "活动已满员", "remainCount");
    }
    seats.take(a.id(), a.remain());
    if (activities.changeCount(a.id(), 1, now) != 1) {
      throw ApiException.conflict(40903, "活动已满员", "remainCount");
    }
  }

  void releaseSeat(Activity a, LocalDateTime now) {
    if (activities.changeCount(a.id(), -1, now) != 1) {
      throw ApiException.system("活动人数状态不一致");
    }
  }

  void settleGroup(long id, Long actor, LocalDateTime now) {
    Activity current = get(id, true);
    if (current.status() == Status.SIGNUP && current.enrollNum() >= current.minNum()) {
      transition(current, Status.GROUPED, actor, "CAPACITY_REACHED", now);
      emit(ActivityEvent.Kind.GROUPED, current, null, now);
    } else if (current.status() == Status.GROUPED && current.enrollNum() < current.minNum()) {
      if (now.isBefore(current.deadline())) {
        transition(current, Status.SIGNUP, actor, "CAPACITY_RELEASED", now);
      } else {
        offline(current, actor, "DEADLINE_WITHOUT_GROUP", now);
        return;
      }
    }
    refreshHot(id, now);
  }

  void transition(Activity a, Status to, Long actor, String reason, LocalDateTime now) {
    activities.status(a.id(), to, now);
    activities.transition(a.id(), null, actor, a.status(), to, reason, now);
  }

  Signup changeSignup(Activity a, Signup s, SignupStatus to, Long actor, String reason, LocalDateTime now) {
    Signup updated = signups.status(s, to, now);
    activities.transition(a.id(), s.id(), actor, s.status(), to, reason, now);
    return updated;
  }

  void verifyClash(Activity a, long user) {
    signups.conflict(user, a).ifPresent(clash -> {
      throw ApiException.conflict(40904,
          "时间冲突：" + clash.title() + " " + ActivityValidator.FORMAT.format(clash.start()), "startTime");
    });
  }

  void emit(ActivityEvent.Kind kind, Activity a, Signup s, LocalDateTime now) {
    events.publishEvent(new ActivityEvent(kind, a.id(), s == null ? null : s.id(), s == null ? null : s.userId(),
        a.start(), now));
  }

  void refreshHot(long id, LocalDateTime now) {
    Activity a = get(id, false);
    boolean visible = (a.status() == Status.SIGNUP || (a.status() == Status.GROUPED && a.remain() > 0))
        && now.isBefore(a.deadline());
    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
      @Override
      public void afterCommit() {
        seats.refreshHot(id, a.enrollNum(), visible);
      }
    });
  }

  private void finishAutomatically(Activity a, LocalDateTime now) {
    for (Signup signup : signups.inStates(a.id(), List.of(SignupStatus.APPROVED))) {
      changeSignup(a, signup, SignupStatus.UNSETTLED, null, "END", now);
    }
    for (Signup signup : signups.inStates(a.id(), List.of(SignupStatus.APPLYING, SignupStatus.WAITLIST))) {
      changeSignup(a, signup, SignupStatus.CANCELED, null, "END", now);
    }
    transition(a, Status.FINISHED, null, "END", now);
    refreshHot(a.id(), now);
  }
}
