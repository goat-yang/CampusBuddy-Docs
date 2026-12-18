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

/** Word list behind SensitiveGate (FR-M8). Rows are inserted by migration or by operations. */
@Entity
@Table(name = "t_sensitive_word")
public class SensitiveWord {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 64)
  private String word;

  @Column(nullable = false, length = 32)
  private String category;

  @Column(nullable = false)
  private boolean enabled;

  @Column(name = "create_time", nullable = false)
  private LocalDateTime createTime;

  @PrePersist
  void creating() {
    if (createTime == null) {
      createTime = LocalDateTime.now(BeijingTime.ZONE);
    }
    if (category == null || category.isBlank()) {
      category = "OTHER";
    }
  }

  public void setWord(String word) {
    this.word = word;
  }

  public void setCategory(String category) {
    this.category = category;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public Long getId() {
    return id;
  }

  public String getWord() {
    return word;
  }

  public String getCategory() {
    return category;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }
}
