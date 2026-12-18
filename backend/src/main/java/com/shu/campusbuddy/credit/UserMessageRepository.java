package com.shu.campusbuddy.credit;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserMessageRepository extends JpaRepository<UserMessage, Long> {

  Optional<UserMessage> findByIdAndUserIdAndDeletedFalse(Long id, Long userId);

  Page<UserMessage> findByUserIdAndDeletedFalseOrderByCreateTimeDescIdDesc(
      Long userId, Pageable pageable);

  long countByUserIdAndDeletedFalse(Long userId);

  long countByUserIdAndReadFlagFalseAndDeletedFalse(Long userId);

  boolean existsByUserIdAndMsgTypeAndBizId(Long userId, String msgType, Long bizId);
}
