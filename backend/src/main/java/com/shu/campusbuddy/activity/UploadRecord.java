package com.shu.campusbuddy.activity;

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
 * Upload receipt. The unique (user_id, idem_key) pair makes the multipart upload
 * replay-safe: sending the same Idempotency-Key twice returns the first URL and stores
 * the file once.
 */
@Entity
@Table(name = "t_upload")
public class UploadRecord {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "idem_key", nullable = false, length = 36)
  private String idemKey;

  @Column(nullable = false, length = 512)
  private String url;

  @Column(name = "create_time", nullable = false)
  private LocalDateTime createTime;

  @PrePersist
  void creating() {
    createTime = LocalDateTime.now(BeijingTime.ZONE);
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

  public String getIdemKey() {
    return idemKey;
  }

  public void setIdemKey(String idemKey) {
    this.idemKey = idemKey;
  }

  public String getUrl() {
    return url;
  }

  public void setUrl(String url) {
    this.url = url;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }
}
