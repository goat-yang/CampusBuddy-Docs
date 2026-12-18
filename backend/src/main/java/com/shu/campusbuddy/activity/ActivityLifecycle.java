package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.BeijingTime;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Drives the activity state machine by time (FR-M4-06, docs/11): a group forms when the lower
 * bound is reached, starts at start_time, ends at end_time, and a signup that never formed a group
 * is taken offline after its deadline. Runs from a scheduled trigger and is callable from tests.
 */
@Service
public class ActivityLifecycle {

  private static final Logger log = LoggerFactory.getLogger(ActivityLifecycle.class);

  private final ActivityRepository activities;
  private final SignupRepository signups;

  public ActivityLifecycle(ActivityRepository activities, SignupRepository signups) {
    this.activities = activities;
    this.signups = signups;
  }

  @Transactional
  public Report advance() {
    return advance(LocalDateTime.now(BeijingTime.ZONE));
  }

  @Transactional
  public Report advance(LocalDateTime now) {
    int grouped = 0;
    int ongoing = 0;
    int finished = 0;
    int offlined = 0;

    for (Activity activity :
        activities.findOpen(
            ActivityVocabulary.PUBLIC_STATUSES, now, now.plusYears(5), org.springframework.data.domain.Pageable.unpaged())) {
      int seated = ActivityVocabulary.withPublisher(signups.countSeats(activity.getId(), ActivityVocabulary.OCCUPYING));
      if (ActivityVocabulary.SIGNUP.equals(activity.getStatus()) && seated >= activity.getMinNum()) {
        activity.setStatus(ActivityVocabulary.GROUPED);
        activities.save(activity);
        grouped++;
      }
      if (!now.isBefore(activity.getEnrollDeadline())
          && seated < activity.getMinNum()
          && ActivityVocabulary.SIGNUP.equals(activity.getStatus())) {
        // The deadline passed without reaching the lower bound, so the group never formed.
        activity.setStatus(ActivityVocabulary.OFFLINE);
        activity.setOfflineReason("截止时未达到成团人数");
        activities.save(activity);
        offlined++;
      }
    }

    List<Activity> started =
        activities.findStarted(List.of(ActivityVocabulary.SIGNUP, ActivityVocabulary.GROUPED), now);
    for (Activity activity : started) {
      activity.setStatus(ActivityVocabulary.ONGOING);
      activities.save(activity);
      ongoing++;
    }

    for (Activity activity : activities.findEnded(List.of(ActivityVocabulary.ONGOING), now)) {
      activity.setStatus(ActivityVocabulary.FINISHED);
      activities.save(activity);
      finished++;
    }

    if (grouped + ongoing + finished + offlined > 0) {
      log.info(
          "lifecycle grouped={} ongoing={} finished={} offlined={}", grouped, ongoing, finished, offlined);
    }
    return new Report(grouped, ongoing, finished, offlined);
  }

  public record Report(int grouped, int ongoing, int finished, int offlined) {}
}
