package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.activity.Activity;
import com.shu.campusbuddy.activity.ActivityImage;
import com.shu.campusbuddy.activity.ActivityImageRepository;
import com.shu.campusbuddy.activity.ActivityTagLink;
import com.shu.campusbuddy.activity.ActivityTagRepository;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.activity.ActivityViews;
import com.shu.campusbuddy.activity.SignupRepository;
import com.shu.campusbuddy.auth.CreditLevels;
import com.shu.campusbuddy.auth.InterestTag;
import com.shu.campusbuddy.auth.TagRepository;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Builds the ActivityDetail shape module D needs for the admin audit queue. Module B's assembler
 * is package-private, so D reads the public repositories directly and keeps the query count
 * bounded: one per relation for the whole page instead of one per row.
 */
@Component
class CreditAssembler {

  private final UserRepository users;
  private final TagRepository tags;
  private final ActivityTagRepository activityTags;
  private final ActivityImageRepository images;
  private final SignupRepository signups;

  CreditAssembler(
      UserRepository users,
      TagRepository tags,
      ActivityTagRepository activityTags,
      ActivityImageRepository images,
      SignupRepository signups) {
    this.users = users;
    this.tags = tags;
    this.activityTags = activityTags;
    this.images = images;
    this.signups = signups;
  }

  List<ActivityViews.Detail> details(Collection<Activity> activities) {
    if (activities.isEmpty()) {
      return List.of();
    }
    List<Long> ids = activities.stream().map(Activity::getId).toList();
    Map<Long, ActivityViews.ActorBrief> actors =
        actors(activities.stream().map(Activity::getPublisherId).toList());
    Map<Long, List<String>> tagNames = tagNames(ids);
    Map<Long, List<String>> imageUrls = imageUrls(ids);
    Map<Long, Integer> seated = seatCounts(ids, ActivityVocabulary.OCCUPYING);
    Map<Long, Integer> waiting = seatCounts(ids, List.of(ActivityVocabulary.WAITLIST));
    List<ActivityViews.Detail> out = new ArrayList<>(activities.size());
    for (Activity activity : activities) {
      ActivityViews.ActorBrief publisher = actors.get(activity.getPublisherId());
      List<String> urls = imageUrls.getOrDefault(activity.getId(), List.of());
      int occupied = ActivityVocabulary.withPublisher(seated.getOrDefault(activity.getId(), 0));
      out.add(
          new ActivityViews.Detail(
              activity.getId(),
              activity.getTitle(),
              activity.getType(),
              tagNames.getOrDefault(activity.getId(), List.of()),
              activity.getCampus(),
              activity.getPlace(),
              ActivityVocabulary.formatTime(activity.getStartTime()),
              ActivityVocabulary.formatTime(activity.getEndTime()),
              ActivityVocabulary.formatTime(activity.getEnrollDeadline()),
              activity.getMinNum(),
              activity.getMaxNum(),
              occupied,
              Math.max(0, activity.getMaxNum() - occupied),
              activity.getStatus(),
              urls.isEmpty() ? activity.getCover() : urls.get(0),
              publisher,
              null,
              activity.getDescription(),
              urls,
              publisher,
              null,
              waiting.getOrDefault(activity.getId(), 0),
              activity.isNeedConfirm(),
              activity.isAllowWaitlist(),
              activity.isPinRequested()));
    }
    return out;
  }

  private Map<Long, ActivityViews.ActorBrief> actors(Collection<Long> userIds) {
    List<Long> ids = userIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
    if (ids.isEmpty()) {
      return Map.of();
    }
    Map<Long, ActivityViews.ActorBrief> out = new LinkedHashMap<>();
    for (UserAccount user : users.findAllById(ids)) {
      int score = Math.max(0, Math.min(100, user.getCreditScore()));
      out.put(
          user.getId(),
          new ActivityViews.ActorBrief(
              user.getId(), user.getNickname(), user.getAvatar(), score, CreditLevels.of(score), user.getCollege()));
    }
    return out;
  }

  private Map<Long, List<String>> tagNames(Collection<Long> activityIds) {
    Map<Long, List<Long>> byActivity = new LinkedHashMap<>();
    for (ActivityTagLink link :
        activityTags.findByActivityIdInOrderByActivityIdAscSortNoAsc(activityIds)) {
      byActivity.computeIfAbsent(link.getActivityId(), ignored -> new ArrayList<>()).add(link.getTagId());
    }
    List<Long> tagIds = byActivity.values().stream().flatMap(List::stream).distinct().toList();
    if (tagIds.isEmpty()) {
      return Map.of();
    }
    Map<Long, String> names =
        tags.findByIdInAndDeletedFalse(tagIds).stream()
            .collect(Collectors.toMap(InterestTag::getId, InterestTag::getName, (first, second) -> first));
    Map<Long, List<String>> out = new LinkedHashMap<>();
    byActivity.forEach(
        (activityId, ids) -> {
          List<String> resolved = new ArrayList<>();
          for (Long tagId : ids) {
            String name = names.get(tagId);
            if (name != null) {
              resolved.add(name);
            }
          }
          out.put(activityId, resolved);
        });
    return out;
  }

  private Map<Long, List<String>> imageUrls(Collection<Long> activityIds) {
    Map<Long, List<String>> out = new HashMap<>();
    for (ActivityImage image :
        images.findByActivityIdInOrderByActivityIdAscSortNoAsc(activityIds)) {
      out.computeIfAbsent(image.getActivityId(), ignored -> new ArrayList<>()).add(image.getUrl());
    }
    return out;
  }

  private Map<Long, Integer> seatCounts(Collection<Long> activityIds, Collection<String> statuses) {
    Map<Long, Integer> out = new HashMap<>();
    for (Object[] row : signups.countSeatsGrouped(activityIds, statuses)) {
      out.put((Long) row[0], ((Number) row[1]).intValue());
    }
    return out;
  }
}
