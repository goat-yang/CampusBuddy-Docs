package com.shu.campusbuddy.activity;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActivityTagRepository extends JpaRepository<ActivityTagLink, ActivityTagLink.Key> {

  List<ActivityTagLink> findByActivityIdOrderBySortNoAsc(Long activityId);

  List<ActivityTagLink> findByActivityIdInOrderByActivityIdAscSortNoAsc(Collection<Long> activityIds);

  @Query("select distinct l.tagId from ActivityTagLink l where l.activityId = :activityId")
  List<Long> findTagIds(@Param("activityId") Long activityId);

  @Modifying
  @Query("delete from ActivityTagLink l where l.activityId = :activityId")
  void deleteByActivityId(@Param("activityId") Long activityId);
}
