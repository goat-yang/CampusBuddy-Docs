package com.shu.campusbuddy.activity;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {

  boolean existsByUserIdAndActivityId(Long userId, Long activityId);

  List<Favorite> findByUserIdOrderByCreateTimeDesc(Long userId);

  List<Favorite> findByUserIdAndActivityIdIn(Long userId, Collection<Long> activityIds);
}
