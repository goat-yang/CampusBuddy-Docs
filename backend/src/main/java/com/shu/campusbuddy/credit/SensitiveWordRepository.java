package com.shu.campusbuddy.credit;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SensitiveWordRepository extends JpaRepository<SensitiveWord, Long> {

  List<SensitiveWord> findByEnabledTrue();
}
