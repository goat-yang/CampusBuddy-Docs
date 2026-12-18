package com.shu.campusbuddy.activity;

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
 * Turns activity rows into contract shapes with a bounded number of queries: one for the
 * publishers, one for the tags, one for the images and one grouped seat count, never one query
 * per row.
 */
@Component
class ActivityAssembler {

  private final UserRepository users;
  private final TagRepository tags;
  private final ActivityTagRepository activityTags;
  private final ActivityImageRepository images;
  private final SignupRepository signups;

  ActivityAssembler(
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

  List<ActivityViews.Card> cards(Collection<Activity> activities) {
    if (activities.isEmpty()) {
      return List.of();
    }
    List<Long> ids = activities.stream().map(Activity::getId).toList();
    Map<Long, ActivityViews.ActorBrief> actors = actors(activities.stream().map(Activity::getPublisherId).toList());
    Map<Long, List<String>> tagNames = tagNames(ids);
    Map<Long, Integer> occupied = seatCounts(ids);
    Map<Long, String> covers = covers(ids);
    List<ActivityViews.Card> out = new ArrayList<>(activities.size());
    for (Activity activity : activities) {
      ActivityViews.Seats seats =
          ActivityViews.seats(activity.getMaxNum(), occupied.getOrDefault(activity.getId(), 0), 0);
      out.add(
          ActivityViews.card(
              activity,
              actors.get(activity.getPublisherId()),
              tagNames.getOrDefault(activity.getId(), List.of()),
              seats,
              covers.get(activity.getId()),
              null));
    }
    return out;
  }

  ActivityViews.Detail detail(Activity activity, Long viewerId) {
    ActivityViews.ActorBrief publisher = actors(List.of(activity.getPublisherId())).get(activity.getPublisherId());
    List<String> tagNames = tagNames(List.of(activity.getId())).getOrDefault(activity.getId(), List.of());
    int occupied = seatCounts(List.of(activity.getId())).getOrDefault(activity.getId(), 0);
    int waiting = signups.findByActivityIdAndStatus(activity.getId(), ActivityVocabulary.WAITLIST).size();
    ActivityViews.Seats seats = ActivityViews.seats(activity.getMaxNum(), occupied, waiting);
    List<String> urls =
        images.findByActivityIdOrderBySortNoAsc(activity.getId()).stream().map(ActivityImage::getUrl).toList();
    String cover = urls.isEmpty() ? activity.getCover() : urls.get(0);
    String mine = null;
    if (viewerId != null) {
      Signup row = signups.findOne(activity.getId(), viewerId);
      mine = row == null ? null : row.getStatus();
    }
    return new ActivityViews.Detail(
        activity.getId(),
        activity.getTitle(),
        activity.getType(),
        tagNames,
        activity.getCampus(),
        activity.getPlace(),
        ActivityVocabulary.formatTime(activity.getStartTime()),
        ActivityVocabulary.formatTime(activity.getEndTime()),
        ActivityVocabulary.formatTime(activity.getEnrollDeadline()),
        activity.getMinNum(),
        activity.getMaxNum(),
        seats.enrollNum(),
        seats.remainCount(),
        activity.getStatus(),
        cover,
        publisher,
        null,
        activity.getDescription(),
        urls,
        publisher,
        mine,
        seats.waitNum(),
        activity.isNeedConfirm(),
        activity.isAllowWaitlist(),
        activity.isPinRequested());
  }

  Map<Long, ActivityViews.ActorBrief> actors(Collection<Long> userIds) {
    List<Long> ids = userIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
    if (ids.isEmpty()) {
      return Map.of();
    }
    Map<Long, ActivityViews.ActorBrief> out = new LinkedHashMap<>();
    for (UserAccount user : users.findAllById(ids)) {
      out.put(user.getId(), ActivityViews.actor(user));
    }
    return out;
  }

  Map<Long, Integer> seatCounts(Collection<Long> activityIds) {
    Map<Long, Integer> out = new HashMap<>();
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
    Map<Long, List<ActivityImage>> grouped = new LinkedHashMap<>();
    for (ActivityImage image : images.findByActivityIdInOrderByActivityIdAscSortNoAsc(activityIds)) {
      grouped.computeIfAbsent(image.getActivityId(), key -> new ArrayList<>()).add(image);
    }
    Map<Long, String> out = new HashMap<>();
    grouped.forEach(
        (activityId, rows) -> {
          if (!rows.isEmpty()) {
            out.put(activityId, rows.get(0).getUrl());
          }
        });
    return out;
  }
}
