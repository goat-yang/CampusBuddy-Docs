package com.shu.campusbuddy.activity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "t_browse_log")
public class BrowseLog {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "activity_id", nullable = false)
  private Long activityId;

  @Column(name = "view_time", nullable = false)
  private LocalDateTime viewTime;

  public Long getId() {
    return id;
  }

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public Long getActivityId() {
    return activityId;
  }

  public void setActivityId(Long activityId) {
    this.activityId = activityId;
  }

  public LocalDateTime getViewTime() {
    return viewTime;
  }

  public void setViewTime(LocalDateTime viewTime) {
    this.viewTime = viewTime;
  }
}
