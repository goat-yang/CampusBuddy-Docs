package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.BeijingTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * One row per user and activity. A canceled enrollment is reused when the same user
 * enrolls again, so the unique index on (activity_id, user_id) keeps holding and a
 * replayed request can never create a second row (RL-01, FR-M4-02).
 */
@Entity
@Table(name = "t_signup")
public class Signup {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "activity_id", nullable = false)
  private Long activityId;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "signup_status", nullable = false, length = 16)
  private String status;

  @Column(name = "apply_msg", length = 200)
  private String applyMsg;

  @Column(name = "signup_time", nullable = false)
  private LocalDateTime signupTime;

  @Column(name = "settle_time")
  private LocalDateTime settleTime;

  @Column(nullable = false)
  private boolean signed;

  @Column(name = "create_time", nullable = false)
  private LocalDateTime createTime;

  @Column(name = "update_time", nullable = false)
  private LocalDateTime updateTime;

  @PrePersist
  void creating() {
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    createTime = now;
    updateTime = now;
    if (signupTime == null) {
      signupTime = now;
    }
  }

  @PreUpdate
  void updating() {
    updateTime = LocalDateTime.now(BeijingTime.ZONE);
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

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getApplyMsg() {
    return applyMsg;
  }

  public void setApplyMsg(String applyMsg) {
    this.applyMsg = applyMsg;
  }

  public LocalDateTime getSignupTime() {
    return signupTime;
  }

  public void setSignupTime(LocalDateTime signupTime) {
    this.signupTime = signupTime;
  }

  public LocalDateTime getSettleTime() {
    return settleTime;
  }

  public void setSettleTime(LocalDateTime settleTime) {
    this.settleTime = settleTime;
  }

  public boolean isSigned() {
    return signed;
  }

  public void setSigned(boolean signed) {
    this.signed = signed;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }

  public LocalDateTime getUpdateTime() {
    return updateTime;
  }
}
