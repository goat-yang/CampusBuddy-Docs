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
 * Activity review. to_user_id is nullable (a review of the activity itself); "one review per
 * reviewer per activity per target" is enforced in ReviewService because a unique index cannot
 * distinguish rows whose target is NULL (docs/11-data-model.md).
 */
@Entity
@Table(name = "t_review")
public class Review {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "activity_id", nullable = false)
  private Long activityId;

  @Column(name = "from_user_id", nullable = false)
  private Long fromUserId;

  @Column(name = "to_user_id")
  private Long toUserId;

  @Column(nullable = false)
  private int score;

  @Column(nullable = false, length = 500)
  private String content;

  @Column(name = "tag_names", length = 200)
  private String tagNames;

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

  public int getScore() {
    return score;
  }

  public void setScore(int score) {
    this.score = score;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String content) {
    this.content = content;
  }

  public String getTagNames() {
    return tagNames;
  }

  public void setTagNames(String tagNames) {
    this.tagNames = tagNames;
  }

  public boolean isDeleted() {
    return deleted;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }
}
