package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.activity.Activity;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.activity.Signup;
import com.shu.campusbuddy.activity.SignupRepository;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.common.ApiException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reviews (contract 36-37, FR-M9). Only someone marked DONE may review, and only within 7 days
 * after the activity ends. The one-review rule is enforced here because a unique index cannot
 * cover a NULL to_user_id (docs/11-data-model.md).
 */
@Service
public class ReviewService {

  private static final int MAX_TAGS = 10;
  private static final int TAG_MAX = 16;
  private static final int TAGS_JOINED_MAX = 200;

  private final ActivityRepository activities;
  private final SignupRepository signups;
  private final ReviewRepository reviews;
  private final UserRepository users;
  private final SensitiveWordGate sensitive;
  private final WriteRateLimiter limiter;

  public ReviewService(
      ActivityRepository activities,
      SignupRepository signups,
      ReviewRepository reviews,
      UserRepository users,
      SensitiveWordGate sensitive,
      WriteRateLimiter limiter) {
    this.activities = activities;
    this.signups = signups;
    this.reviews = reviews;
    this.users = users;
    this.sensitive = sensitive;
    this.limiter = limiter;
  }

  @Transactional
  public boolean create(long userId, CreditRequests.Review request) {
    limiter.check(userId, "REVIEW");
    long activityId = CreditText.positive("activityId", request.activityId);
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (request.score == null || request.score < 1 || request.score > 5) {
      throw ApiException.bad("score", "score 需要在 1 到 5 之间");
    }
    String content = CreditText.required(request.content, "content", 500);
    Long toUserId = request.toUserId;
    if (toUserId != null) {
      if (toUserId <= 0) {
        throw ApiException.bad("toUserId", "toUserId 不合法");
      }
      users.findById(toUserId).filter(row -> !row.isDeleted()).orElseThrow(ApiException::notFound);
    }
    Signup signup = signups.findOne(activityId, userId);
    java.time.LocalDateTime now = java.time.LocalDateTime.now(com.shu.campusbuddy.common.BeijingTime.ZONE);
    boolean finished = ActivityVocabulary.FINISHED.equals(activity.getStatus());
    boolean inWindow =
        activity.getEndTime() != null && !now.isAfter(activity.getEndTime().plusDays(7));
    if (!finished || signup == null || !ActivityVocabulary.DONE.equals(signup.getStatus()) || !inWindow) {
      throw ApiException.forbidden("活动结束后 7 日内，只有已确认完成的人可以评价", "activityId");
    }
    if (toUserId != null) {
      if (reviews.existsByActivityIdAndFromUserIdAndToUserId(activityId, userId, toUserId)) {
        throw ApiException.conflict(40901, "你已评价过该活动中的该用户", "activityId");
      }
    } else if (reviews.existsByActivityIdAndFromUserIdAndToUserIdIsNull(activityId, userId)) {
      throw ApiException.conflict(40901, "你已评价过该活动", "activityId");
    }
    sensitive.check("content", content);
    Review row = new Review();
    row.setActivityId(activityId);
    row.setFromUserId(userId);
    row.setToUserId(toUserId);
    row.setScore(request.score);
    row.setContent(content);
    row.setTagNames(tagNames(request.tags));
    reviews.save(row);
    return true;
  }

  public CreditViews.Page list(long activityId, int pageNum, int pageSize) {
    activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    Page<Review> page =
        reviews.findByActivityIdAndDeletedFalseOrderByCreateTimeDescIdDesc(
            activityId, PageRequest.of(Math.max(0, pageNum - 1), pageSize));
    List<Long> userIds = page.getContent().stream().map(Review::getFromUserId).distinct().toList();
    Map<Long, UserAccount> byId = new HashMap<>();
    for (UserAccount user : users.findAllById(userIds)) {
      byId.put(user.getId(), user);
    }
    List<CreditViews.ReviewItem> list = new ArrayList<>();
    for (Review row : page.getContent()) {
      UserAccount from = byId.get(row.getFromUserId());
      if (from == null) {
        continue;
      }
      list.add(
          new CreditViews.ReviewItem(
              CreditViews.brief(from),
              row.getScore(),
              row.getContent(),
              CreditViews.time(row.getCreateTime())));
    }
    return new CreditViews.Page(page.getTotalElements(), list);
  }

  private static String tagNames(List<String> tags) {
    if (tags == null || tags.isEmpty()) {
      return null;
    }
    if (tags.size() > MAX_TAGS) {
      throw ApiException.bad("tags", "tags 最多 " + MAX_TAGS + " 个");
    }
    Set<String> distinct = new LinkedHashSet<>();
    for (String raw : tags) {
      if (raw == null || raw.trim().isEmpty()) {
        throw ApiException.bad("tags", "tags 不能包含空值");
      }
      String value = raw.trim();
      if (value.codePointCount(0, value.length()) > TAG_MAX) {
        throw ApiException.bad("tags", "标签过长");
      }
      distinct.add(value);
    }
    String joined = String.join(",", distinct);
    if (joined.length() > TAGS_JOINED_MAX) {
      throw ApiException.bad("tags", "tags 过多");
    }
    return joined;
  }
}
