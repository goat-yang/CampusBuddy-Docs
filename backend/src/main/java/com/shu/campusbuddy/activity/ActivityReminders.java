package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.BeijingTime;
import com.shu.campusbuddy.credit.NotificationService;
import com.shu.campusbuddy.credit.UserMessageRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;

/** 活动开始前 30 分钟发站内信。没有微信模板，这里不发订阅消息。 */
@Service
public class ActivityReminders {

  static final String TYPE = "ACTIVITY_REMIND";

  private final ActivityRepository activities;
  private final SignupRepository signups;
  private final NotificationService notifications;
  private final UserMessageRepository messages;
  private final ActivityPolicy policy;

  public ActivityReminders(
      ActivityRepository activities,
      SignupRepository signups,
      NotificationService notifications,
      UserMessageRepository messages,
      ActivityPolicy policy) {
    this.activities = activities;
    this.signups = signups;
    this.notifications = notifications;
    this.messages = messages;
    this.policy = policy;
  }

  public int remind() {
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    int lead = Math.max(5, Math.min(180, policy.getRemindMinutes()));
    List<Activity> due =
        activities.findStartingBetween(
            List.of(ActivityVocabulary.SIGNUP, ActivityVocabulary.GROUPED), now, now.plusMinutes(lead));
    int sent = 0;
    for (Activity activity : due) {
      sent += notify(activity.getPublisherId(), activity);
      for (Signup signup : signups.findByActivityIdAndStatusIn(activity.getId(), ActivityVocabulary.OCCUPYING)) {
        sent += notify(signup.getUserId(), activity);
      }
    }
    return sent;
  }

  private int notify(Long userId, Activity activity) {
    if (userId == null || userId <= 0) {
      return 0;
    }
    if (messages.existsByUserIdAndMsgTypeAndBizId(userId, TYPE, activity.getId())) {
      return 0;
    }
    notifications.create(
        userId,
        TYPE,
        "活动即将开始",
        activity.getTitle() + " 即将开始",
        activity.getId());
    return 1;
  }
}
