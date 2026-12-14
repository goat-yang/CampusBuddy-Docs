package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.common.BeijingTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** Audit trail of every admin write: who changed what, before and after, from where. */
@Entity
@Table(name = "t_admin_op_log")
public class AdminOpLog {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "admin_id", nullable = false)
  private Long adminId;

  @Column(nullable = false, length = 32)
  private String module;

  @Column(nullable = false, length = 32)
  private String action;

  @Column(nullable = false, length = 64)
  private String target;

  @Column(name = "before_json", length = 2000)
  private String beforeJson;

  @Column(name = "after_json", length = 2000)
  private String afterJson;

  @Column(length = 64)
  private String ip;

  @Column(name = "create_time", nullable = false)
  private LocalDateTime createTime;

  @PrePersist
  void creating() {
    if (createTime == null) {
      createTime = LocalDateTime.now(BeijingTime.ZONE);
    }
  }

  public Long getId() {
    return id;
  }

  public Long getAdminId() {
    return adminId;
  }

  public void setAdminId(Long adminId) {
    this.adminId = adminId;
  }

  public String getModule() {
    return module;
  }

  public void setModule(String module) {
    this.module = module;
  }

  public String getAction() {
    return action;
  }

  public void setAction(String action) {
    this.action = action;
  }

  public String getTarget() {
    return target;
  }

  public void setTarget(String target) {
    this.target = target;
  }

  public String getBeforeJson() {
    return beforeJson;
  }

  public void setBeforeJson(String beforeJson) {
    this.beforeJson = beforeJson;
  }

  public String getAfterJson() {
    return afterJson;
  }

  public void setAfterJson(String afterJson) {
    this.afterJson = afterJson;
  }

  public String getIp() {
    return ip;
  }

  public void setIp(String ip) {
    this.ip = ip;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }
}
