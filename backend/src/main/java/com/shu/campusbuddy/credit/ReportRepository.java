package com.shu.campusbuddy.credit;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReportRepository extends JpaRepository<Report, Long> {

  Optional<Report> findByIdAndReporterIdAndDeletedFalse(Long id, Long reporterId);

  Optional<Report> findByIdAndDeletedFalse(Long id);

  Page<Report> findByDeletedFalseOrderByCreateTimeDescIdDesc(Pageable pageable);

  Page<Report> findByDeletedFalseAndStatusOrderByCreateTimeDescIdDesc(String status, Pageable pageable);

  @Query(
      "select count(r) from Report r where r.deleted = false and r.status not in ('HANDLED', 'CONFIRMED', 'DENIED')")
  long countOpen();

  @Query(
      "select count(r) from Report r where r.deleted = false and r.status not in ('HANDLED', 'CONFIRMED', 'DENIED') and r.createTime < :deadline")
  long countOverdue(@Param("deadline") LocalDateTime deadline);

  @Query(
      "select r.createTime, r.updateTime from Report r where r.deleted = false and r.status in ('HANDLED', 'CONFIRMED', 'DENIED')")
  List<Object[]> handledSpans();
}
