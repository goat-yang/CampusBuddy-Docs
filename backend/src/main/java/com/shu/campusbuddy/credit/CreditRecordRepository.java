package com.shu.campusbuddy.credit;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Insert-only ledger. No saveAndFlush of an existing row, no update statement anywhere. */
public interface CreditRecordRepository extends JpaRepository<CreditRecord, Long> {

  boolean existsByUserId(Long userId);

  List<CreditRecord> findByUserIdAndDeletedFalseOrderByCreateTimeDescIdDesc(
      Long userId, Pageable pageable);

  long countByUserIdAndDeletedFalse(Long userId);
}
