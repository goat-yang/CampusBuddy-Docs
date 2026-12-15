package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.shu.campusbuddy.activity.ActivityAccess.*;
import static com.shu.campusbuddy.activity.ActivityModel.*;
import static com.shu.campusbuddy.activity.ActivityValidator.FORMAT;

@Service
class ActivitySeries {
  private final JdbcClient db;
  private final ActivityMapper mapper;
  private final ActivityLifecycle lifecycle;
  private final ActivityService activities;
  private final ActivityValidator validator;

  ActivitySeries(JdbcClient db, ActivityMapper mapper, ActivityLifecycle lifecycle, ActivityService activities,
                 ActivityValidator validator) {
    this.db = db;
    this.mapper = mapper;
    this.lifecycle = lifecycle;
    this.activities = activities;
    this.validator = validator;
  }

  @Transactional
  public Schedule create(long draft, int intervalDays, int occurrences) {
    var actor = current();
    bound(actor);
    if (intervalDays < 1 || intervalDays > 365 || occurrences < 2 || occurrences > 12) {
      throw ApiException.bad("series", "间隔支持 1–365 天，期数支持 2–12 场");
    }
    var anchor = lifecycle.get(draft, true);
    owner(anchor, actor);
    LocalDateTime now = validator.now();
    if (anchor.status() != Status.DRAFT || anchor.start().isBefore(now.plusMinutes(30))) {
      throw state("周期模板必须是未开始的活动草稿");
    }
    if (db.sql("SELECT COUNT(*) FROM t_activity_series_instance WHERE activity_id=:draft")
        .param("draft", draft).query(Integer.class).single() != 0) {
      throw state("该草稿已属于一个周期");
    }
    var key = new GeneratedKeyHolder();
    db.sql("""
        INSERT INTO t_activity_series (publisher_id,anchor_activity_id,interval_days,occurrence_count,active,create_time,update_time)
        VALUES (:actor,:draft,:interval,:count,TRUE,:now,:now)
        """).param("actor", actor.id()).param("draft", draft).param("interval", intervalDays)
        .param("count", occurrences).param("now", now).update(key, "id");
    long series = key.getKey().longValue();
    var tagIds = mapper.tagIds(draft);
    var images = mapper.images(draft);
    var ids = new ArrayList<Long>();
    for (int i = 0; i < occurrences; i++) {
      long offset = (long) intervalDays * i;
      long id = draft;
      if (i != 0) {
        var request = new ActivityRequests.Write(anchor.title(), anchor.type(), tagIds, anchor.description(),
            anchor.campus(), anchor.place(), anchor.placeNote(), FORMAT.format(anchor.start().plusDays(offset)),
            FORMAT.format(anchor.end().plusDays(offset)), FORMAT.format(anchor.deadline().plusDays(offset)),
            anchor.minNum(), anchor.maxNum(), images, anchor.needConfirm(), Status.DRAFT);
        id = activities.create(request).id();
      }
      db.sql("""
          INSERT INTO t_activity_series_instance (series_id,occurrence_no,activity_id) VALUES (:series,:i,:activity)
          """).param("series", series).param("i", i + 1).param("activity", id).update();
      ids.add(id);
    }
    return new Schedule(series, intervalDays, true, List.copyOf(ids));
  }

  @Transactional(readOnly = true)
  public Schedule get(long id) {
    return schedule(id, false);
  }

  @Transactional
  public Schedule close(long id) {
    var schedule = schedule(id, true);
    if (schedule.active()) {
      for (long activity : schedule.activityIds()) {
        if (mapper.activity(activity, true).filter(a -> a.status() == Status.DRAFT).isPresent()) {
          activities.delete(activity);
        }
      }
      db.sql("UPDATE t_activity_series SET active=FALSE,update_time=:now WHERE id=:id")
          .param("now", validator.now()).param("id", id).update();
    }
    return new Schedule(id, schedule.intervalDays(), false, schedule.activityIds());
  }

  private Schedule schedule(long id, boolean lock) {
    var header = db.sql("""
        SELECT interval_days,active FROM t_activity_series WHERE id=:id AND publisher_id=:user
        """ + (lock ? " FOR UPDATE" : "")).param("id", id).param("user", current().id())
        .query((rs, row) -> new Header(rs.getInt("interval_days"), rs.getBoolean("active")))
        .optional().orElseThrow(ApiException::notFound);
    var items = db.sql("""
        SELECT activity_id FROM t_activity_series_instance WHERE series_id=:id ORDER BY occurrence_no
        """).param("id", id).query(Long.class).list();
    return new Schedule(id, header.days(), header.active(), items);
  }

  private record Header(int days, boolean active) {}
  record Schedule(long id, int intervalDays, boolean active, List<Long> activityIds) {}
}
