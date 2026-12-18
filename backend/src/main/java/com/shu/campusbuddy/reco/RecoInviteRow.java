package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.common.BeijingTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** A targeted invitation from a publisher to one candidate (FR-M5-08, P2). */
@Entity
@Table(name = "t_reco_invite")
public class RecoInviteRow {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "activity_id", nullable = false)
  private Long activityId;

  @Column(name = "from_user_id", nullable = false)
  private Long fromUserId;

  @Column(name = "to_user_id", nullable = false)
  private Long toUserId;

  @Column(name = "create_time", nullable = false)
  private LocalDateTime createTime;

  @PrePersist
  void creating() {
    createTime = LocalDateTime.now(BeijingTime.ZONE);
  }

  public Long getId() {
    return id;
  }

  public Long getActivityId() {
    return activityId;
  }

  public void setActivityId(Long activityId) {
    this.activityId = activityId;
  }

  public Long getFromUserId() {
    return fromUserId;
  }

  public void setFromUserId(Long fromUserId) {
    this.fromUserId = fromUserId;
  }

  public Long getToUserId() {
    return toUserId;
  }

  public void setToUserId(Long toUserId) {
    this.toUserId = toUserId;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }
}
