package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.BeijingTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 最近 100 条浏览。同一活动重复打开只更新时间，不新增一行。 */
@Service
public class BrowseHistory {

  private static final int KEEP = 100;

  private final BrowseLogRepository logs;
  private final ActivityRepository activities;

  public BrowseHistory(BrowseLogRepository logs, ActivityRepository activities) {
    this.logs = logs;
    this.activities = activities;
  }

  @Transactional
  public void record(long userId, long activityId) {
    if (userId <= 0) {
      return;
    }
    BrowseLog row = logs.findByUserIdAndActivityId(userId, activityId);
    if (row == null) {
      row = new BrowseLog();
      row.setUserId(userId);
      row.setActivityId(activityId);
    }
    row.setViewTime(java.time.LocalDateTime.now(BeijingTime.ZONE));
    logs.save(row);
    List<BrowseLog> all = logs.findByUserIdOrderByViewTimeDescIdDesc(userId);
    if (all.size() > KEEP) {
      logs.deleteAll(all.subList(KEEP, all.size()));
    }
  }

  public List<Footprint> recent(long userId) {
    List<BrowseLog> rows = logs.findByUserIdOrderByViewTimeDescIdDesc(userId);
    if (rows.size() > KEEP) {
      rows = rows.subList(0, KEEP);
    }
    java.util.Map<Long, Activity> byId = new java.util.HashMap<>();
    List<Long> ids = rows.stream().map(BrowseLog::getActivityId).distinct().toList();
    if (!ids.isEmpty()) {
      for (Activity activity : activities.findByIdInAndDeletedFalse(ids)) {
        byId.put(activity.getId(), activity);
      }
    }
    List<Footprint> out = new java.util.ArrayList<>();
    for (BrowseLog row : rows) {
      Activity activity = byId.get(row.getActivityId());
      out.add(
          new Footprint(
              row.getActivityId(),
              activity == null ? "活动已删除" : activity.getTitle(),
              ActivityVocabulary.formatTime(row.getViewTime())));
    }
    return out;
  }

  public record Footprint(long activityId, String title, String viewTime) {}
}
