package com.shu.campusbuddy.activity;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BrowseLogRepository extends JpaRepository<BrowseLog, Long> {

  BrowseLog findByUserIdAndActivityId(Long userId, Long activityId);

  List<BrowseLog> findByUserIdOrderByViewTimeDescIdDesc(Long userId);
}
