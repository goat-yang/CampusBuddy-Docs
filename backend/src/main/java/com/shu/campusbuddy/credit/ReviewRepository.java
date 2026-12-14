package com.shu.campusbuddy.credit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewRepository extends JpaRepository<Review, Long> {

  boolean existsByActivityIdAndFromUserIdAndToUserId(Long activityId, Long fromUserId, Long toUserId);

  boolean existsByActivityIdAndFromUserIdAndToUserIdIsNull(Long activityId, Long fromUserId);

  Page<Review> findByActivityIdAndDeletedFalseOrderByCreateTimeDescIdDesc(
      Long activityId, Pageable pageable);
}
