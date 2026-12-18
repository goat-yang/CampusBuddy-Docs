package com.shu.campusbuddy.activity;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UploadRepository extends JpaRepository<UploadRecord, Long> {

  Optional<UploadRecord> findByUserIdAndIdemKey(Long userId, String idemKey);
}
