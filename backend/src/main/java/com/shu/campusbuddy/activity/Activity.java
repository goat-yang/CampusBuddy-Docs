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
 * One buddy activity. Seats are never stored as a counter here: the authoritative
 * number of occupying signups is counted from t_signup inside the same transaction
 * that takes the publisher row lock, so two concurrent enrollments cannot both win
 * the last seat (RL-01).
 */
@Entity
@Table(name = "t_activity")
public class Activity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "publisher_id", nullable = false)
  private Long publisherId;

  @Column(nullable = false, length = 40)
  private String title;

  @Column(name = "activity_type", nullable = false, length = 16)
  private String type;

  @Column(nullable = false, length = 16)
  private String campus;

  @Column(nullable = false, length = 40)
  private String place;

  @Column(name = "place_note", length = 80)
  private String placeNote;

  @Column(nullable = false, length = 2000)
  private String description;

  @Column(length = 512)
  private String cover;

  @Column(name = "start_time", nullable = false)
  private LocalDateTime startTime;

  @Column(name = "end_time", nullable = false)
  private LocalDateTime endTime;

  @Column(name = "enroll_deadline", nullable = false)
  private LocalDateTime enrollDeadline;

  @Column(name = "min_num", nullable = false)
  private int minNum;

  @Column(name = "max_num", nullable = false)
  private int maxNum;

  @Column(name = "need_confirm", nullable = false)
  private boolean needConfirm;

  @Column(name = "allow_waitlist", nullable = false)
  private boolean allowWaitlist = true;

  @Column(name = "pin_requested", nullable = false)
  private boolean pinRequested;

  @Column(name = "activity_status", nullable = false, length = 16)
  private String status;

  @Column(name = "sign_code", length = 6)
  private String signCode;

  @Column(name = "offline_reason", length = 200)
  private String offlineReason;

  @Column(name = "reject_reason", length = 200)
  private String rejectReason;

  @Column(name = "audit_admin_id")
  private Long auditAdminId;

  @Column(name = "audit_time")
  private LocalDateTime auditTime;

  @Column(nullable = false)
  private boolean deleted;

  @Column(name = "create_time", nullable = false)
  private LocalDateTime createTime;

  @Column(name = "update_time", nullable = false)
  private LocalDateTime updateTime;

  @PrePersist
  void creating() {
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    createTime = now;
    updateTime = now;
  }

  @PreUpdate
  void updating() {
    updateTime = LocalDateTime.now(BeijingTime.ZONE);
  }

  public Long getId() {
    return id;
  }

  public Long getPublisherId() {
    return publisherId;
  }

  public void setPublisherId(Long publisherId) {
    this.publisherId = publisherId;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getType() {
    return type;
  }

  public void setType(String type) {
    this.type = type;
  }

  public String getCampus() {
    return campus;
  }

  public void setCampus(String campus) {
    this.campus = campus;
  }

  public String getPlace() {
    return place;
  }

  public void setPlace(String place) {
    this.place = place;
  }

  public String getPlaceNote() {
    return placeNote;
  }

  public void setPlaceNote(String placeNote) {
    this.placeNote = placeNote;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public String getCover() {
    return cover;
  }

  public void setCover(String cover) {
    this.cover = cover;
  }

  public LocalDateTime getStartTime() {
    return startTime;
  }

  public void setStartTime(LocalDateTime startTime) {
    this.startTime = startTime;
  }

  public LocalDateTime getEndTime() {
    return endTime;
  }

  public void setEndTime(LocalDateTime endTime) {
    this.endTime = endTime;
  }

  public LocalDateTime getEnrollDeadline() {
    return enrollDeadline;
  }

  public void setEnrollDeadline(LocalDateTime enrollDeadline) {
    this.enrollDeadline = enrollDeadline;
  }

  public int getMinNum() {
    return minNum;
  }

  public void setMinNum(int minNum) {
    this.minNum = minNum;
  }

  public int getMaxNum() {
    return maxNum;
  }

  public void setMaxNum(int maxNum) {
    this.maxNum = maxNum;
  }

  public boolean isNeedConfirm() {
    return needConfirm;
  }

  public void setNeedConfirm(boolean needConfirm) {
    this.needConfirm = needConfirm;
  }

  public boolean isAllowWaitlist() {
    return allowWaitlist;
  }

  public void setAllowWaitlist(boolean allowWaitlist) {
    this.allowWaitlist = allowWaitlist;
  }

  public boolean isPinRequested() {
    return pinRequested;
  }

  public void setPinRequested(boolean pinRequested) {
    this.pinRequested = pinRequested;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getSignCode() {
    return signCode;
  }

  public void setSignCode(String signCode) {
    this.signCode = signCode;
  }

  public String getOfflineReason() {
    return offlineReason;
  }

  public void setOfflineReason(String offlineReason) {
    this.offlineReason = offlineReason;
  }

  public String getRejectReason() {
    return rejectReason;
  }

  public void setRejectReason(String rejectReason) {
    this.rejectReason = rejectReason;
  }

  public Long getAuditAdminId() {
    return auditAdminId;
  }

  public void setAuditAdminId(Long auditAdminId) {
    this.auditAdminId = auditAdminId;
  }

  public LocalDateTime getAuditTime() {
    return auditTime;
  }

  public void setAuditTime(LocalDateTime auditTime) {
    this.auditTime = auditTime;
  }

  public boolean isDeleted() {
    return deleted;
  }

  public void setDeleted(boolean deleted) {
    this.deleted = deleted;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }

  public LocalDateTime getUpdateTime() {
    return updateTime;
  }
}
