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

/**
 * One immutable credit ledger row. There is deliberately no update path: CreditLedger.append is
 * the only writer, and it inserts here and updates the cached t_user.credit_score column in the
 * same transaction, so the cache can always be audited against the ledger (RL-05).
 */
@Entity
@Table(name = "t_credit_record")
public class CreditRecord {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  /** Effective change after the 0..100 clamp, so sum(change_score) stays equal to the cache. */
  @Column(name = "change_score", nullable = false)
  private int changeScore;

  @Column(name = "before_score", nullable = false)
  private int beforeScore;

  @Column(name = "after_score", nullable = false)
  private int afterScore;

  @Column(nullable = false, length = 200)
  private String reason;

  @Column(name = "biz_type", nullable = false, length = 32)
  private String bizType;

  @Column(name = "operator_id")
  private Long operatorId;

  @Column(name = "ref_type", length = 16)
  private String refType;

  @Column(name = "ref_id")
  private Long refId;

  @Column(nullable = false)
  private boolean deleted;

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

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public int getChangeScore() {
    return changeScore;
  }

  public void setChangeScore(int changeScore) {
    this.changeScore = changeScore;
  }

  public int getBeforeScore() {
    return beforeScore;
  }

  public void setBeforeScore(int beforeScore) {
    this.beforeScore = beforeScore;
  }

  public int getAfterScore() {
    return afterScore;
  }

  public void setAfterScore(int afterScore) {
    this.afterScore = afterScore;
  }

  public String getReason() {
    return reason;
  }

  public void setReason(String reason) {
    this.reason = reason;
  }

  public String getBizType() {
    return bizType;
  }

  public void setBizType(String bizType) {
    this.bizType = bizType;
  }

  public Long getOperatorId() {
    return operatorId;
  }

  public void setOperatorId(Long operatorId) {
    this.operatorId = operatorId;
  }

  public String getRefType() {
    return refType;
  }

  public void setRefType(String refType) {
    this.refType = refType;
  }

  public Long getRefId() {
    return refId;
  }

  public void setRefId(Long refId) {
    this.refId = refId;
  }

  public boolean isDeleted() {
    return deleted;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }
}
