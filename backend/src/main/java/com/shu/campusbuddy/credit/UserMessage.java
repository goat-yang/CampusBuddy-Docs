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

/** One station message (站内信). Written by module D listeners after the caller's transaction commits. */
@Entity
@Table(name = "t_message")
public class UserMessage {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "msg_type", nullable = false, length = 32)
  private String msgType;

  @Column(nullable = false, length = 100)
  private String title;

  @Column(nullable = false, length = 500)
  private String content;

  @Column(name = "biz_id")
  private Long bizId;

  @Column(name = "read_flag", nullable = false)
  private boolean readFlag;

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

  public String getMsgType() {
    return msgType;
  }

  public void setMsgType(String msgType) {
    this.msgType = msgType;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String content) {
    this.content = content;
  }

  public Long getBizId() {
    return bizId;
  }

  public void setBizId(Long bizId) {
    this.bizId = bizId;
  }

  public boolean isReadFlag() {
    return readFlag;
  }

  public void setReadFlag(boolean readFlag) {
    this.readFlag = readFlag;
  }

  public boolean isDeleted() {
    return deleted;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }
}
