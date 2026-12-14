package com.shu.campusbuddy.credit;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<Report, Long> {

  Optional<Report> findByIdAndReporterIdAndDeletedFalse(Long id, Long reporterId);

  Optional<Report> findByIdAndDeletedFalse(Long id);

  Page<Report> findByDeletedFalseOrderByCreateTimeDescIdDesc(Pageable pageable);
}
