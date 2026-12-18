package com.shu.campusbuddy.activity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.Objects;

/** Activity to tag link. Primary key is the pair, so one tag cannot be attached twice. */
@Entity
@Table(name = "t_activity_tag")
@IdClass(ActivityTagLink.Key.class)
public class ActivityTagLink {

  @Id
  @Column(name = "activity_id", nullable = false)
  private Long activityId;

  @Id
  @Column(name = "tag_id", nullable = false)
  private Long tagId;

  @Column(name = "sort_no", nullable = false)
  private int sortNo;

  public Long getActivityId() {
    return activityId;
  }

  public void setActivityId(Long activityId) {
    this.activityId = activityId;
  }

  public Long getTagId() {
    return tagId;
  }

  public void setTagId(Long tagId) {
    this.tagId = tagId;
  }

  public int getSortNo() {
    return sortNo;
  }

  public void setSortNo(int sortNo) {
    this.sortNo = sortNo;
  }

  public static final class Key implements Serializable {

    private Long activityId;
    private Long tagId;

    public Key() {}

    public Key(Long activityId, Long tagId) {
      this.activityId = activityId;
      this.tagId = tagId;
    }

    @Override
    public boolean equals(Object other) {
      if (this == other) {
        return true;
      }
      if (!(other instanceof Key key)) {
        return false;
      }
      return Objects.equals(activityId, key.activityId) && Objects.equals(tagId, key.tagId);
    }

    @Override
    public int hashCode() {
      return Objects.hash(activityId, tagId);
    }
  }
}
