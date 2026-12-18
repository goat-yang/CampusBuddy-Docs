package com.shu.campusbuddy.activity;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SignupRepository extends JpaRepository<Signup, Long> {

  List<Signup> findByActivityIdOrderBySignupTimeAscIdAsc(Long activityId);

  List<Signup> findByUserIdOrderBySignupTimeDesc(Long userId);

  List<Signup> findByActivityIdAndStatus(Long activityId, String status);

  List<Signup> findByActivityIdAndStatusIn(Long activityId, Collection<String> statuses);

  @Query("select s from Signup s where s.activityId = :activityId and s.userId = :userId")
  Signup findOne(@Param("activityId") Long activityId, @Param("userId") Long userId);

  long countByActivityIdAndStatusIn(Long activityId, Collection<String> statuses);

  long countByUserIdAndStatus(Long userId, String status);

  @Query(
      "select count(s) from Signup s where s.activityId = :activityId and s.status in :statuses")
  int countSeats(@Param("activityId") Long activityId, @Param("statuses") Collection<String> statuses);

  @Query(
      "select s.activityId, count(s) from Signup s"
          + " where s.activityId in :activityIds and s.status in :statuses"
          + " group by s.activityId")
  java.util.List<Object[]> countSeatsGrouped(
      @Param("activityIds") Collection<Long> activityIds, @Param("statuses") Collection<String> statuses);

  @Query(
      "select s from Signup s where s.userId = :userId and s.status in :statuses"
          + " and s.activityId <> :excludeActivityId")
  List<Signup> findOccupying(
      @Param("userId") Long userId,
      @Param("statuses") Collection<String> statuses,
      @Param("excludeActivityId") Long excludeActivityId);

  @Modifying
  @Query("delete from Signup s where s.activityId = :activityId")
  void deleteByActivityId(@Param("activityId") Long activityId);

  List<Signup> findByActivityIdAndUserIdIn(Long activityId, Collection<Long> userIds);
}
