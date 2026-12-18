package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.auth.UserAccount;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Serializes ledger appends for one user: the row lock makes read-before, insert and cache update
 * atomic, so two concurrent score changes cannot both read the same before_score.
 */
public interface CreditUserRepository extends JpaRepository<UserAccount, Long> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from UserAccount u where u.id = :id and u.deleted = false")
  Optional<UserAccount> lockById(@Param("id") Long id);
}
