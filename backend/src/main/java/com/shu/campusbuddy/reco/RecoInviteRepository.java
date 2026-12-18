package com.shu.campusbuddy.reco;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecoInviteRepository extends JpaRepository<RecoInviteRow, Long> {

  boolean existsByActivityIdAndToUserId(Long activityId, Long toUserId);

  List<RecoInviteRow> findByFromUserIdAndCreateTimeAfter(Long fromUserId, LocalDateTime after);
}
