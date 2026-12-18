package com.shu.campusbuddy.credit;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreditAppealRepository extends JpaRepository<CreditAppeal, Long> {

  boolean existsByRecordId(Long recordId);

  @Query("select a.recordId from CreditAppeal a where a.recordId in :ids")
  List<Long> findRecordIds(@Param("ids") Collection<Long> ids);

  Page<CreditAppeal> findByStatusOrderByCreateTimeAscIdAsc(String status, Pageable pageable);

  Page<CreditAppeal> findAllByOrderByCreateTimeDescIdDesc(Pageable pageable);
}
