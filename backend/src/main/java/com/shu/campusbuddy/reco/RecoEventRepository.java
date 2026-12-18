package com.shu.campusbuddy.reco;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecoEventRepository extends JpaRepository<RecoEventRow, Long> {

  long countByEventType(String eventType);

  @Query("select e.activityId from RecoEventRow e where e.userId = :userId and e.eventType = :eventType")
  List<Long> findActivityIdsByUserAndType(@Param("userId") Long userId, @Param("eventType") String eventType);

  @Query(
      "select count(e) from RecoEventRow e where e.userId = :userId and e.activityId = :activityId"
          + " and e.eventType = :eventType")
  long countFor(
      @Param("userId") Long userId, @Param("activityId") Long activityId, @Param("eventType") String eventType);

  long countByEventTypeAndCreateTimeAfter(String eventType, LocalDateTime after);
}
