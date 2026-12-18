package com.shu.campusbuddy.credit;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Long> {

  boolean existsByActivityIdAndFromUserIdAndToUserId(Long activityId, Long fromUserId, Long toUserId);

  boolean existsByActivityIdAndFromUserIdAndToUserIdIsNull(Long activityId, Long fromUserId);

  Page<Review> findByActivityIdAndDeletedFalseOrderByCreateTimeDescIdDesc(
      Long activityId, Pageable pageable);

  @Query(
      "select coalesce(avg(r.score), 0), count(r) from Review r, com.shu.campusbuddy.activity.Activity a "
          + "where r.deleted = false and r.activityId = a.id and a.deleted = false and "
          + "(r.toUserId = :userId or (r.toUserId is null and a.publisherId = :userId))")
  List<Object[]> summaryForUser(@Param("userId") long userId);
}
