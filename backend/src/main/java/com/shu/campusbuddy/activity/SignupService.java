package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.Hashes;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static com.shu.campusbuddy.activity.ActivityAccess.*;
import static com.shu.campusbuddy.activity.ActivityModel.*;

@Service
class SignupService {
  private final ActivityMapper activities;
  private final SignupMapper signups;
  private final ActivityLifecycle lifecycle;
  private final ActivityService views;
  private final ActivityValidator validator;
  private final boolean waitlistEnabled;
  private final int signMinutes;

  SignupService(ActivityMapper activities, SignupMapper signups, ActivityLifecycle lifecycle,
                ActivityService views, ActivityValidator validator,
                @Value("${campusbuddy.activity.waitlist-enabled:true}") boolean waitlistEnabled,
                @Value("${campusbuddy.activity.sign-token-minutes:10}") int signMinutes) {
    this.activities = activities;
    this.signups = signups;
    this.lifecycle = lifecycle;
    this.views = views;
    this.validator = validator;
    this.waitlistEnabled = waitlistEnabled;
    this.signMinutes = signMinutes;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ActivityViews.Enrolled enroll(long id, ActivityRequests.Enroll request) {
    var actor = current();
    bound(actor);
    var a = lifecycle.get(id, true);
    LocalDateTime now = validator.now();
    open(a, now);
    var existing = signups.forUser(id, actor.id()).orElse(null);
    if (a.publisherId() == actor.id() || (existing != null && existing.status() != SignupStatus.CANCELED)) {
      throw ApiException.conflict(40902, "请勿重复报名", "activityId");
    }
    boolean full = a.remain() == 0;
    if (full && !waitlistEnabled) {
      throw ApiException.conflict(40903, "活动已满员", "remainCount");
    }
    eligibleAccount(actor.id());
    lifecycle.verifyClash(a, actor.id());
    SignupStatus status = full ? SignupStatus.WAITLIST
        : a.needConfirm() ? SignupStatus.APPLYING : SignupStatus.APPROVED;
    if (status == SignupStatus.APPROVED) {
      lifecycle.takeSeat(a, now);
    }
    Signup signup = existing == null ? signups.create(id, actor.id(), status, request.applyMsg(), now)
        : signups.reopen(existing, status, request.applyMsg(), now);
    activities.transition(id, signup.id(), actor.id(), existing == null ? null : existing.status(), status, "ENROLL", now);
    if (status == SignupStatus.APPROVED) {
      lifecycle.settleGroup(id, actor.id(), now);
    }
    return new ActivityViews.Enrolled(signup.id(), status, lifecycle.get(id, false).remain());
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ActivityViews.Canceled cancel(long id) {
    var actor = current();
    var a = lifecycle.get(id, true);
    var signup = signups.forUser(id, actor.id()).orElseThrow(ApiException::notFound);
    if (a.publisherId() == actor.id()) {
      throw ApiException.forbidden("发起人应通过下架处理自己的活动", null);
    }
    LocalDateTime now = validator.now();
    beforeStart(a, now);
    if (!List.of(SignupStatus.APPROVED, SignupStatus.WAITLIST, SignupStatus.APPLYING).contains(signup.status())) {
      throw state("当前报名状态不允许取消");
    }
    lifecycle.changeSignup(a, signup, SignupStatus.CANCELED, actor.id(), "CANCEL", now);
    Long promoted = null;
    if (signup.status() == SignupStatus.APPROVED) {
      lifecycle.releaseSeat(a, now);
      promoted = promote(id, now);
      lifecycle.settleGroup(id, actor.id(), now);
      lifecycle.emit(ActivityEvent.Kind.CANCELED, a, signup, now);
    }
    return new ActivityViews.Canceled(lifecycle.get(id, false).remain(), promoted);
  }

  @Transactional(readOnly = true)
  public ActivityViews.PageResult<ActivityViews.Enrollment> list(long id, Page page) {
    manager(lifecycle.get(id, false), current());
    return new ActivityViews.PageResult<>(signups.count(id), signups.page(id, page).stream().map(views::enrollment).toList());
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ActivityViews.Enrollment audit(long signupId, ActivityRequests.Review request) {
    var actor = current();
    var target = signups.byId(signupId).orElseThrow(ApiException::notFound);
    var a = lifecycle.get(target.activityId(), true);
    manager(a, actor);
    // An enrollment can change while waiting for the activity lock.
    var signup = signups.byId(signupId).orElseThrow(ApiException::notFound);
    if (signup.userId() == a.publisherId()) {
      throw ApiException.forbidden("发起人报名记录不能审批或移除", null);
    }
    LocalDateTime now = validator.now();
    beforeStart(a, now);
    String reason = request.reason() == null || request.reason().isBlank() ? request.action().name() : request.reason();
    Signup updated;
    switch (request.action()) {
      case APPROVE -> {
        open(a, now);
        pending(a, signup);
        eligibleAccount(signup.userId());
        lifecycle.verifyClash(a, signup.userId());
        lifecycle.takeSeat(a, now);
        updated = lifecycle.changeSignup(a, signup, SignupStatus.APPROVED, actor.id(), reason, now);
        lifecycle.settleGroup(a.id(), actor.id(), now);
      }
      case REJECT -> {
        pending(a, signup);
        updated = lifecycle.changeSignup(a, signup, SignupStatus.REJECTED, actor.id(), reason, now);
      }
      case REMOVE -> {
        if (signup.status() != SignupStatus.APPROVED && signup.status() != SignupStatus.WAITLIST
            && signup.status() != SignupStatus.APPLYING) {
          throw state("当前报名不可移出");
        }
        updated = lifecycle.changeSignup(a, signup, SignupStatus.CANCELED, actor.id(), reason, now);
        if (signup.status() == SignupStatus.APPROVED) {
          lifecycle.releaseSeat(a, now);
          promote(a.id(), now);
          lifecycle.settleGroup(a.id(), actor.id(), now);
        }
      }
      default -> throw state("未识别的审批动作");
    }
    return views.enrollment(updated);
  }

  @Transactional
  public ActivityViews.Signed sign(long id, ActivityRequests.Sign request) {
    var actor = current();
    var a = lifecycle.get(id, true);
    LocalDateTime now = validator.now();
    if (!(a.status() == Status.GROUPED || a.status() == Status.ONGOING)
        || now.isBefore(a.start().minusMinutes(signMinutes)) || !now.isBefore(a.end())) {
      throw state("当前不在签到时段");
    }
    var signup = signups.forUser(id, actor.id()).orElse(null);
    if (signup == null || signup.status() != SignupStatus.APPROVED) {
      throw ApiException.forbidden("只有已通过报名的本人可以签到", null);
    }
    if (a.signTokenHash() == null || a.signTokenExpiresAt() == null || !now.isBefore(a.signTokenExpiresAt())
        || !MessageDigest.isEqual(Hashes.sha256Hex(request.token()).getBytes(StandardCharsets.US_ASCII),
            a.signTokenHash().getBytes(StandardCharsets.US_ASCII))) {
      throw ApiException.bad("token", "签到码无效或已过期");
    }
    if (signup.signedTime() == null) {
      signups.signed(signup.id(), now);
      activities.transition(id, signup.id(), actor.id(), signup.status(), signup.status(), "SIGN", now);
    }
    return new ActivityViews.Signed(true);
  }

  @Transactional
  public IssuedSignToken issueToken(long id) {
    var a = lifecycle.get(id, true);
    manager(a, current());
    LocalDateTime now = validator.now();
    if (!(a.status() == Status.GROUPED || a.status() == Status.ONGOING)
        || now.isBefore(a.start().minusMinutes(signMinutes)) || !now.isBefore(a.end())) {
      throw state("当前不在签到时段");
    }
    var token = UUID.randomUUID().toString();
    var expires = now.plusMinutes(signMinutes);
    if (expires.isAfter(a.end())) {
      expires = a.end();
    }
    activities.signToken(id, Hashes.sha256Hex(token), expires, now);
    return new IssuedSignToken(token, ActivityValidator.FORMAT.format(expires));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ActivityViews.Finished finish(long id, ActivityRequests.Finish request) {
    var actor = current();
    var a = lifecycle.get(id, true);
    owner(a, actor);
    LocalDateTime now = validator.now();
    if (now.isBefore(a.end()) || !List.of(Status.GROUPED, Status.ONGOING, Status.FINISHED).contains(a.status())) {
      throw state("活动结束后才可确认到场");
    }
    lifecycle.advance(id);
    var changes = new HashMap<Long, Boolean>();
    for (var attendance : request.records()) {
      if (changes.putIfAbsent(attendance.userId(), attendance.present()) != null) {
        throw ApiException.bad("records", "同一报名人不能重复标记");
      }
    }
    int marked = 0;
    for (var change : changes.entrySet()) {
      var signup = signups.forUser(id, change.getKey()).orElse(null);
      if (signup == null) {
        throw ApiException.bad("records", "到场记录包含无效报名人");
      }
      boolean present = change.getValue();
      SignupStatus outcome = present ? SignupStatus.DONE : SignupStatus.NOSHOW;
      if (signup.status() == outcome) {
        continue;
      }
      if (signup.status() != SignupStatus.UNSETTLED) {
        throw state("报名尚未具备结算资格或已有不同的结算结果");
      }
      lifecycle.changeSignup(a, signup, outcome, actor.id(), "ATTENDANCE", now);
      lifecycle.emit(present ? ActivityEvent.Kind.PRESENT : ActivityEvent.Kind.ABSENT, a, signup, now);
      marked++;
    }
    int unsettled = signups.inStates(id, List.of(SignupStatus.UNSETTLED)).size();
    return new ActivityViews.Finished(marked, unsettled);
  }

  @Transactional(readOnly = true)
  public String export(long id) {
    manager(lifecycle.get(id, false), current());
    StringBuilder csv = new StringBuilder("enrollmentId,activityId,nickname,status,signupTime,signedTime\r\n");
    for (Signup signup : signups.all(id)) {
      csv.append(signup.id()).append(',').append(id).append(',')
          .append(csvCell(views.account(signup.userId()).nickname())).append(',')
          .append(signup.status()).append(',').append(ActivityValidator.FORMAT.format(signup.signupTime())).append(',')
          .append(signup.signedTime() == null ? "" : ActivityValidator.FORMAT.format(signup.signedTime())).append("\r\n");
    }
    return csv.toString();
  }

  private Long promote(long id, LocalDateTime now) {
    Activity a = lifecycle.get(id, true);
    if (!now.isBefore(a.deadline()) || a.remain() == 0) {
      return null;
    }
    var queue = signups.inStates(id, List.of(SignupStatus.WAITLIST));
    // Every cross-activity qualification check shares the user row lock. Lock
    // multiple candidates in the same user ID order regardless of FIFO order.
    activities.lockAccounts(queue.stream().map(Signup::userId).sorted().toList());
    for (Signup candidate : queue) {
      var account = activities.account(candidate.userId(), false);
      if (account.isEmpty() || !allowed(account.get(), false) || signups.conflict(candidate.userId(), a).isPresent()) {
        lifecycle.changeSignup(a, candidate, SignupStatus.REJECTED, null, "PROMOTION_INELIGIBLE", now);
        continue;
      }
      SignupStatus next = a.needConfirm() ? SignupStatus.APPLYING : SignupStatus.APPROVED;
      if (next == SignupStatus.APPROVED) {
        lifecycle.takeSeat(a, now);
      }
      lifecycle.changeSignup(a, candidate, next, null, "PROMOTE", now);
      lifecycle.emit(ActivityEvent.Kind.PROMOTED, a, candidate, now);
      return candidate.userId();
    }
    return null;
  }

  private void eligibleAccount(long id) {
    var account = activities.account(id, true).orElseThrow(ApiException::notFound);
    if (!allowed(account, false)) {
      throw ApiException.forbidden("当前账号不允许报名", null);
    }
  }

  private static void pending(Activity a, Signup signup) {
    if (!a.needConfirm() || signup.status() != SignupStatus.APPLYING) {
      throw state("只有需要确认的待审核报名可审批");
    }
  }

  private static void beforeStart(Activity a, LocalDateTime now) {
    if (!List.of(Status.SIGNUP, Status.GROUPED).contains(a.status()) || !now.isBefore(a.start())) {
      throw state("活动当前不接受报名变更");
    }
  }

  private static void open(Activity a, LocalDateTime now) {
    beforeStart(a, now);
    if (!now.isBefore(a.deadline())) {
      throw state("报名已截止");
    }
  }

  private static String csvCell(String value) {
    String stripped = value.stripLeading();
    if ((!stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0)
        || value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")) {
      value = "'" + value;
    }
    return "\"" + value.replace("\"", "\"\"") + "\"";
  }

  record IssuedSignToken(String token, String expiresAt) {}
}
