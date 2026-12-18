package com.shu.campusbuddy.credit;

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

/** One report ticket. A reporter may only read their own ticket; admins handle tickets under /admin. */
@Entity
@Table(name = "t_report")
public class Report {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "reporter_id", nullable = false)
  private Long reporterId;

  @Column(name = "target_type", nullable = false, length = 16)
  private String targetType;

  @Column(name = "target_id", nullable = false)
  private Long targetId;

  @Column(name = "reason_type", nullable = false, length = 16)
  private String reasonType;

  @Column(nullable = false, length = 500)
  private String content;

  @Column(name = "evidence_urls", length = 1000)
  private String evidenceUrls;

  @Column(nullable = false, length = 16)
  private String status;

  @Column(length = 500)
  private String result;

  @Column(name = "handler_id")
  private Long handlerId;

  @Column(name = "claim_admin_id")
  private Long claimAdminId;

  @Column(name = "claim_time")
  private LocalDateTime claimTime;

  @Column(nullable = false)
  private boolean deleted;

  @Column(name = "create_time", nullable = false)
  private LocalDateTime createTime;

  @Column(name = "update_time", nullable = false)
  private LocalDateTime updateTime;

  @PrePersist
  void creating() {
    LocalDateTime now = LocalDateTime.now(BeijingTime.ZONE);
    if (createTime == null) {
      createTime = now;
    }
    updateTime = now;
    if (status == null) {
      status = "PENDING";
    }
  }

  @PreUpdate
  void updating() {
    updateTime = LocalDateTime.now(BeijingTime.ZONE);
  }

  public Long getId() {
    return id;
  }

  public Long getReporterId() {
    return reporterId;
  }

  public void setReporterId(Long reporterId) {
    this.reporterId = reporterId;
  }

  public String getTargetType() {
    return targetType;
  }

  public void setTargetType(String targetType) {
    this.targetType = targetType;
  }

  public Long getTargetId() {
    return targetId;
  }

  public void setTargetId(Long targetId) {
    this.targetId = targetId;
  }

  public String getReasonType() {
    return reasonType;
  }

  public void setReasonType(String reasonType) {
    this.reasonType = reasonType;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String content) {
    this.content = content;
  }

  public String getEvidenceUrls() {
    return evidenceUrls;
  }

  public void setEvidenceUrls(String evidenceUrls) {
    this.evidenceUrls = evidenceUrls;
  }

  public boolean isClosed() {
    return "HANDLED".equals(status) || "CONFIRMED".equals(status) || "DENIED".equals(status);
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public String getResult() {
    return result;
  }

  public void setResult(String result) {
    this.result = result;
  }

  public Long getHandlerId() {
    return handlerId;
  }

  public void setHandlerId(Long handlerId) {
    this.handlerId = handlerId;
  }

  public Long getClaimAdminId() {
    return claimAdminId;
  }

  public void setClaimAdminId(Long claimAdminId) {
    this.claimAdminId = claimAdminId;
  }

  public LocalDateTime getClaimTime() {
    return claimTime;
  }

  public void setClaimTime(LocalDateTime claimTime) {
    this.claimTime = claimTime;
  }

  public boolean isDeleted() {
    return deleted;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }

  public LocalDateTime getUpdateTime() {
    return updateTime;
  }
}
