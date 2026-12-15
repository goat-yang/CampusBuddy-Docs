package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.CreditLevels;
import com.shu.campusbuddy.common.ApiException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.shu.campusbuddy.activity.ActivityAccess.*;
import static com.shu.campusbuddy.activity.ActivityModel.*;
import static com.shu.campusbuddy.activity.ActivityValidator.FORMAT;

@Service
class ActivityService {
  private final ActivityMapper activities;
  private final SignupMapper signups;
  private final ActivityValidator validator;
  private final ActivityLifecycle lifecycle;
  private final SeatReservations seats;
  private final ActivityCatalog catalog;
  private final int dailyLimit;
  private final List<String> localBlockedWords;

  ActivityService(ActivityMapper activities, SignupMapper signups, ActivityValidator validator,
                  ActivityLifecycle lifecycle, SeatReservations seats, ActivityCatalog catalog,
                  @Value("${campusbuddy.activity.daily-publish-limit:3}") int dailyLimit,
                  @Value("${campusbuddy.activity.local-blocked-words:}") List<String> localBlockedWords) {
    this.activities = activities;
    this.signups = signups;
    this.validator = validator;
    this.lifecycle = lifecycle;
    this.seats = seats;
    this.catalog = catalog;
    this.dailyLimit = dailyLimit;
    this.localBlockedWords = localBlockedWords.stream().map(String::strip).filter(word -> !word.isEmpty()).toList();
  }

  @Transactional
  public ActivityViews.ActivityStatus create(ActivityRequests.Write request) {
    var actor = current();
    bound(actor);
    LocalDateTime now = validator.now();
    var times = validator.activity(request, now, true);
    catalog.requireEnabled(request.type());
    checkText(request.title(), request.description(), request.place(), request.placeNote());
    checkPublisher(actor.id(), request.status() == Status.PENDING, 0, now);
    long id = activities.create(actor.id(), request, times, now);
    activities.replaceMediaAndTags(id, request.tagIds(), request.imageUrls());
    activities.transition(id, null, actor.id(), null, request.status(), "CREATE", now);
    return new ActivityViews.ActivityStatus(id, request.status());
  }

  @Transactional
  public ActivityViews.Detail update(long id, ActivityRequests.Write request) {
    var actor = current();
    bound(actor);
    Activity activity = lifecycle.get(id, true);
    owner(activity, actor);
    LocalDateTime now = validator.now();
    boolean fullEdit = activity.status() == Status.DRAFT || activity.status() == Status.PENDING
        || activity.status() == Status.REJECTED;
    var times = validator.activity(request, now, fullEdit);
    checkText(request.title(), request.description(), request.place(), request.placeNote());
    if (activity.status() == Status.SIGNUP && now.isBefore(activity.deadline())) {
      checkPublisher(actor.id(), false, id, now);
      checkFixedFields(activity, request, times);
      activities.updateDescription(id, request.description(), request.placeNote(), now);
    } else {
      if (!fullEdit || (activity.status() == Status.PENDING && request.status() == Status.DRAFT)
          || (activity.status() == Status.REJECTED && request.status() != Status.DRAFT)) {
        throw state("当前活动状态不允许编辑或切换");
      }
      boolean submit = activity.status() != Status.PENDING && request.status() == Status.PENDING;
      catalog.requireEnabled(request.type());
      checkPublisher(actor.id(), submit, id, now);
      var submitted = submit ? now : activities.submitted(id);
      activities.update(id, request, times, now, submitted);
      activities.replaceMediaAndTags(id, request.tagIds(), request.imageUrls());
      if (activity.status() != request.status()) {
        activities.transition(id, null, actor.id(), activity.status(), request.status(), "EDIT", now);
      }
    }
    return detail(id);
  }

  @Transactional
  public ActivityViews.ActivityStatus offline(long id, ActivityRequests.Offline request) {
    var actor = current();
    Activity activity = lifecycle.get(id, true);
    owner(activity, actor);
    if (!List.of(Status.PENDING, Status.SIGNUP, Status.GROUPED).contains(activity.status())
        || !validator.now().isBefore(activity.start())) {
      throw state("当前活动状态不允许下架");
    }
    lifecycle.offline(activity, actor.id(), request.reason() == null ? "OFFLINE" : "OFFLINE: " + request.reason(),
        validator.now());
    return new ActivityViews.ActivityStatus(id, Status.OFFLINE);
  }

  @Transactional
  public void delete(long id) {
    var actor = current();
    Activity activity = lifecycle.get(id, true);
    owner(activity, actor);
    if (!List.of(Status.DRAFT, Status.REJECTED, Status.OFFLINE).contains(activity.status())) {
      throw state("只有草稿、已驳回或已下架的活动可删除");
    }
    LocalDateTime now = validator.now();
    activities.softDelete(id, now);
    activities.transition(id, null, actor.id(), activity.status(), activity.status(), "SOFT_DELETE", now);
  }

  ActivityViews.Detail detail(long id) {
    var actor = current();
    Activity activity = lifecycle.get(id, false);
    var mine = signups.forUser(id, actor.id()).orElse(null);
    if (!List.of(Status.SIGNUP, Status.GROUPED, Status.ONGOING, Status.FINISHED).contains(activity.status())
        && activity.publisherId() != actor.id() && !admin(actor)
        && (activity.status() != Status.OFFLINE || mine == null)) {
      throw ApiException.notFound();
    }
    var images = activities.images(id);
    var card = card(activity, images);
    return new ActivityViews.Detail(card, activity.description(), images, card.publisher(),
        mine == null ? null : mine.status(), signups.waiting(id), activity.needConfirm());
  }

  ActivityViews.PageResult<ActivityViews.Card> list(Type type, String tag, Campus campus, String keyword,
      TimeRange range, String from, String to, Integer credit, Sort sort, Page page) {
    var actor = current();
    if (keyword != null && keyword.length() > 40) {
      throw ApiException.bad("keyword", "关键词不超过 40 字");
    }
    if (credit != null && (credit < 0 || credit > 100)) {
      throw ApiException.bad("minCredit", "信用分须在 0–100 之间");
    }
    LocalDateTime now = validator.now();
    LocalDateTime lower = null;
    LocalDateTime upper = null;
    if (range != null) {
      var today = now.toLocalDate();
      lower = switch (range) {
        case tonight -> today.atTime(18, 0);
        case tomorrow -> today.plusDays(1).atStartOfDay();
        case week -> today.atStartOfDay();
        case custom -> ActivityValidator.time(from, "startFrom");
      };
      upper = switch (range) {
        case tonight -> today.atTime(LocalTime.of(23, 59, 59));
        case tomorrow -> today.plusDays(1).atTime(23, 59, 59);
        case week -> today.plusDays(6).atTime(23, 59, 59);
        case custom -> ActivityValidator.time(to, "startTo");
      };
      if (upper.isBefore(lower)) {
        throw ApiException.bad("startTo", "筛选结束时间不能早于开始时间");
      }
    }
    var filter = new Filter(type, tag, campus, keyword, lower, upper, credit, sort);
    return cards(activities.publicList(filter, account(actor.id()).campus(), page, now, null));
  }

  ActivityViews.CardList hot(int size) {
    current();
    var page = ActivityValidator.page(1, size);
    var filter = new Filter(null, null, null, null, null, null, null, Sort.hot);
    var ids = seats.hotIds(size * 4);
    var ranked = activities.publicList(filter, null, ActivityValidator.page(1, 50), validator.now(), ids);
    var byId = ranked.items().stream().collect(java.util.stream.Collectors.toMap(Activity::id, item -> item));
    var result = new java.util.LinkedHashMap<Long, Activity>();
    ids.stream().map(byId::get).filter(Objects::nonNull).limit(size).forEach(item -> result.put(item.id(), item));
    if (result.size() < size) {
      activities.publicList(filter, null, page, validator.now(), null).items()
          .forEach(item -> result.putIfAbsent(item.id(), item));
    }
    return new ActivityViews.CardList(result.values().stream().limit(size).map(this::card).toList());
  }

  ActivityViews.PageResult<ActivityViews.Card> mine(Role role, Page page) {
    return cards(activities.mine(current().id(), role, page));
  }

  ActivityViews.PageResult<ActivityViews.Card> favorites(Page page) {
    return cards(activities.favorites(current().id(), page, validator.now()));
  }

  @Transactional
  public ActivityViews.Favorited favorite(long id) {
    var actor = current();
    Activity activity = lifecycle.get(id, true);
    if (!List.of(Status.SIGNUP, Status.GROUPED, Status.ONGOING, Status.FINISHED).contains(activity.status())) {
      throw ApiException.notFound();
    }
    activities.favorite(actor.id(), id, validator.now());
    return new ActivityViews.Favorited(true);
  }

  ActivityViews.Enrollment enrollment(Signup signup) {
    return new ActivityViews.Enrollment(signup.id(), signup.activityId(), brief(account(signup.userId())),
        signup.status(), signup.applyMsg(), FORMAT.format(signup.signupTime()));
  }

  Account account(long id) {
    return activities.account(id, false).orElseThrow(ApiException::notFound);
  }

  private void checkPublisher(long user, boolean submit, long activity, LocalDateTime now) {
    var account = activities.account(user, true).orElseThrow(ApiException::notFound);
    if (!allowed(account, true)) {
      throw ApiException.forbidden("当前账号不允许发布活动", null);
    }
    if (submit && activities.dailySubmissions(user, now, activity) >= dailyLimit) {
      throw new ApiException(429, 42900, "已达到每日发布上限", null, true, null);
    }
  }

  private void checkText(String... fields) {
    for (String value : fields) {
      if (value != null && localBlockedWords.stream().anyMatch(value::contains)) {
        throw ApiException.bad("description", "活动内容包含受限制词语");
      }
    }
  }

  private void checkFixedFields(Activity a, ActivityRequests.Write r, ActivityValidator.Times times) {
    if (!a.title().equals(r.title()) || a.type() != r.type() || a.campus() != r.campus()
        || !a.place().equals(r.place()) || !a.start().equals(times.start()) || !a.end().equals(times.end())
        || !a.deadline().equals(times.deadline()) || a.minNum() != r.minNum() || a.maxNum() != r.maxNum()
        || a.needConfirm() != Boolean.TRUE.equals(r.needConfirm()) || r.status() != Status.PENDING
        || !activities.tagIds(a.id()).equals(r.tagIds()) || !activities.images(a.id()).equals(r.imageUrls())) {
      throw state("报名中只允许修改说明与地点补充");
    }
  }

  private ActivityViews.PageResult<ActivityViews.Card> cards(ActivityMapper.Rows rows) {
    return new ActivityViews.PageResult<>(rows.total(), rows.items().stream().map(this::card).toList());
  }

  private ActivityViews.Card card(Activity activity) {
    return card(activity, activities.images(activity.id()));
  }

  private ActivityViews.Card card(Activity a, List<String> images) {
    return new ActivityViews.Card(a.id(), a.title(), a.type(), activities.tags(a.id()), a.campus(), a.place(),
        FORMAT.format(a.start()), FORMAT.format(a.end()), FORMAT.format(a.deadline()), a.minNum(),
        a.maxNum(), a.enrollNum(), a.remain(), a.status(), images.isEmpty() ? null : images.getFirst(),
        brief(account(a.publisherId())), null);
  }

  private static ActivityViews.UserBrief brief(Account a) {
    return new ActivityViews.UserBrief(a.id(), a.nickname(), a.avatar(), a.credit(), CreditLevels.of(a.credit()), a.college());
  }
}
