package com.shu.campusbuddy.activity;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActivityRepository extends JpaRepository<Activity, Long>, JpaSpecificationExecutor<Activity> {

  Optional<Activity> findByIdAndDeletedFalse(Long id);

  /**
   * Take the publisher row lock before counting seats. Every enrollment path goes through this
   * call, so the count and the insert that follows are serialized per activity and two people
   * cannot both win the last seat (RL-01).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Activity a where a.id = :id and a.deleted = false")
  Optional<Activity> lockById(@Param("id") Long id);

  @Query(
      "select a from Activity a where a.deleted = false and a.status in :statuses"
          + " and a.startTime > :now and a.startTime < :before")
  List<Activity> findOpen(
      @Param("statuses") Collection<String> statuses,
      @Param("now") LocalDateTime now,
      @Param("before") LocalDateTime before,
      Pageable pageable);

  @Query(
      "select a from Activity a where a.deleted = false and a.status in :statuses and a.startTime <= :now")
  List<Activity> findStarted(@Param("statuses") Collection<String> statuses, @Param("now") LocalDateTime now);

  @Query(
      "select a from Activity a where a.deleted = false and a.status in :statuses and a.endTime <= :now")
  List<Activity> findEnded(@Param("statuses") Collection<String> statuses, @Param("now") LocalDateTime now);

  @Query(
      "select count(a) from Activity a where a.publisherId = :publisherId"
          + " and a.status <> 'DRAFT' and a.createTime >= :from and a.createTime < :to")
  long countPublishedBetween(
      @Param("publisherId") Long publisherId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

  List<Activity> findByIdInAndDeletedFalse(Collection<Long> ids);

  @Query(
      "select a from Activity a where a.deleted = false and a.status in :statuses"
          + " and a.startTime > :now and a.startTime <= :until")
  List<Activity> findStartingBetween(
      @Param("statuses") Collection<String> statuses,
      @Param("now") LocalDateTime now,
      @Param("until") LocalDateTime until);

  @Query(
      "select a from Activity a where a.deleted = false and a.publisherId = :publisherId"
          + " order by a.startTime desc")
  List<Activity> findMine(@Param("publisherId") Long publisherId, Pageable pageable);

  @Query(
      "select count(a) from Activity a where a.deleted = false and a.publisherId = :publisherId")
  long countMine(@Param("publisherId") Long publisherId);

  /**
   * Public list query. Every optional filter is passed as a concrete sentinel value instead of
   * null, so Hibernate never has to infer the type of an unbound parameter. The statement is
   * parameterised, so no user text is concatenated into SQL (SE-06).
   */
  @Query(
      "select a from Activity a where a.deleted = false and a.status in :statuses and a.startTime > :now"
          + " and (:type = '' or a.type = :type)"
          + " and (:campus = '' or a.campus = :campus)"
          + " and a.startTime >= :fromTime and a.startTime <= :toTime"
          + " and (:keyword = '' or lower(a.title) like :keywordLike)"
          + " and (:tagName = '' or exists (select 1 from ActivityTagLink l, InterestTag t"
          + "      where l.activityId = a.id and l.tagId = t.id and t.name = :tagName))"
          + " and (:minCredit < 0 or exists (select 1 from UserAccount u"
          + "      where u.id = a.publisherId and u.creditScore >= :minCredit))"
          + " order by a.startTime asc")
  List<Activity> search(
      @Param("statuses") Collection<String> statuses,
      @Param("now") LocalDateTime now,
      @Param("type") String type,
      @Param("campus") String campus,
      @Param("fromTime") LocalDateTime fromTime,
      @Param("toTime") LocalDateTime toTime,
      @Param("keyword") String keyword,
      @Param("keywordLike") String keywordLike,
      @Param("tagName") String tagName,
      @Param("minCredit") int minCredit,
      Pageable pageable);

  @Query(
      "select count(a) from Activity a where a.deleted = false and a.status in :statuses and a.startTime > :now"
          + " and (:type = '' or a.type = :type)"
          + " and (:campus = '' or a.campus = :campus)"
          + " and a.startTime >= :fromTime and a.startTime <= :toTime"
          + " and (:keyword = '' or lower(a.title) like :keywordLike)"
          + " and (:tagName = '' or exists (select 1 from ActivityTagLink l, InterestTag t"
          + "      where l.activityId = a.id and l.tagId = t.id and t.name = :tagName))"
          + " and (:minCredit < 0 or exists (select 1 from UserAccount u"
          + "      where u.id = a.publisherId and u.creditScore >= :minCredit))")
  long countSearch(
      @Param("statuses") Collection<String> statuses,
      @Param("now") LocalDateTime now,
      @Param("type") String type,
      @Param("campus") String campus,
      @Param("fromTime") LocalDateTime fromTime,
      @Param("toTime") LocalDateTime toTime,
      @Param("keyword") String keyword,
      @Param("keywordLike") String keywordLike,
      @Param("tagName") String tagName,
      @Param("minCredit") int minCredit);
}
