package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.activity.Activity;
import com.shu.campusbuddy.activity.ActivityImage;
import com.shu.campusbuddy.activity.ActivityImageRepository;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.activity.ActivityTagLink;
import com.shu.campusbuddy.activity.ActivityViews;
import com.shu.campusbuddy.activity.ActivityVocabulary;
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
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Builds contract ActivityCard objects for module C. Module B owns card assembly for its own
 * endpoints; C needs the same shape for ranked results, so it reads the same public repositories
 * instead of reaching into B's package-private assembler.
 */
@Component
class RecoCards {

  private final UserRepository users;
  private final TagRepository tags;
  private final RecoTagRepository activityTags;
  private final ActivityImageRepository images;
  private final SignupRepository signups;
  private final ActivityRepository activities;

  RecoCards(
      UserRepository users,
      TagRepository tags,
      RecoTagRepository activityTags,
      ActivityImageRepository images,
      SignupRepository signups,
      ActivityRepository activities) {
    this.users = users;
    this.tags = tags;
    this.activityTags = activityTags;
    this.images = images;
    this.signups = signups;
    this.activities = activities;
  }

  List<ActivityViews.Card> cards(List<Activity> ordered, Map<Long, String> reasons) {
    if (ordered.isEmpty()) {
      return List.of();
    }
    List<Long> ids = ordered.stream().map(Activity::getId).toList();
    Map<Long, ActivityViews.ActorBrief> actors =
        actors(ordered.stream().map(Activity::getPublisherId).toList());
    Map<Long, List<String>> tagNames = tagNames(ids);
    Map<Long, Integer> occupied = seatCounts(ids);
    Map<Long, String> covers = covers(ids);
    List<ActivityViews.Card> out = new ArrayList<>(ordered.size());
    for (Activity activity : ordered) {
      int used = Math.max(0, occupied.getOrDefault(activity.getId(), 0));
      int remain = Math.max(0, activity.getMaxNum() - used);
      out.add(
          new ActivityViews.Card(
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
              used,
              remain,
              activity.getStatus(),
              covers.get(activity.getId()),
              actors.get(activity.getPublisherId()),
              reasons == null ? null : reasons.get(activity.getId())));
    }
    return out;
  }

  Map<Long, ActivityViews.ActorBrief> actors(Collection<Long> userIds) {
    List<Long> ids = userIds.stream().filter(Objects::nonNull).distinct().toList();
    Map<Long, ActivityViews.ActorBrief> out = new LinkedHashMap<>();
    if (ids.isEmpty()) {
      return out;
    }
    for (UserAccount user : users.findAllById(ids)) {
      int score = Math.max(0, Math.min(100, user.getCreditScore()));
      out.put(
          user.getId(),
          new ActivityViews.ActorBrief(
              user.getId(),
              user.getNickname(),
              user.getAvatar(),
              score,
              CreditLevels.of(score),
              user.getCollege()));
    }
    return out;
  }

  Map<Long, Integer> seatCounts(Collection<Long> activityIds) {
    Map<Long, Integer> out = new HashMap<>();
    if (activityIds.isEmpty()) {
      return out;
    }
    for (Long id : activityIds) {
      if (id != null) {
        out.put(id, 1);
      }
    }
    for (Object[] row : signups.countSeatsGrouped(activityIds, ActivityVocabulary.OCCUPYING)) {
      out.put((Long) row[0], ActivityVocabulary.withPublisher(((Number) row[1]).intValue()));
    }
    return out;
  }

  Map<Long, List<String>> tagNames(Collection<Long> activityIds) {
    Map<Long, List<Long>> byActivity = new LinkedHashMap<>();
    for (ActivityTagLink link : activityTags.findByActivityIdInOrderByActivityIdAscSortNoAsc(activityIds)) {
      byActivity.computeIfAbsent(link.getActivityId(), key -> new ArrayList<>()).add(link.getTagId());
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

  private Map<Long, String> covers(Collection<Long> activityIds) {
    Map<Long, String> out = new HashMap<>();
    for (ActivityImage image : images.findByActivityIdInOrderByActivityIdAscSortNoAsc(activityIds)) {
      out.putIfAbsent(image.getActivityId(), image.getUrl());
    }
    return out;
  }

  /** Re-reads activities in the given id order, dropping rows that disappeared meanwhile. */
  List<Activity> inOrder(List<Long> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    Map<Long, Activity> byId = new HashMap<>();
    for (Activity activity : activities.findByIdInAndDeletedFalse(ids)) {
      byId.put(activity.getId(), activity);
    }
    List<Activity> out = new ArrayList<>(ids.size());
    for (Long id : ids) {
      Activity activity = byId.get(id);
      if (activity != null) {
        out.add(activity);
      }
    }
    return out;
  }
}
