package com.shu.campusbuddy.activity;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActivityImageRepository extends JpaRepository<ActivityImage, Long> {

  List<ActivityImage> findByActivityIdOrderBySortNoAsc(Long activityId);

  List<ActivityImage> findByActivityIdInOrderByActivityIdAscSortNoAsc(Collection<Long> activityIds);

  @Modifying
  @Query("delete from ActivityImage i where i.activityId = :activityId")
  void deleteByActivityId(@Param("activityId") Long activityId);
}
