package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.auth.UserAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Admin user search. Optional filters use a concrete empty-string sentinel, so no user text is
 * ever concatenated into the statement (SE-06) and the bound parameter type is always known.
 */
public interface AdminUserRepository extends JpaRepository<UserAccount, Long> {

  @Query(
      value =
          "select u from UserAccount u where u.deleted = false"
              + " and u.role <> 'ADMIN'"
              + " and (:nickname = '' or lower(u.nickname) like :nicknameLike)"
              + " and (:college = '' or lower(u.college) like :collegeLike)"
              + " and u.creditScore >= :creditMin and u.creditScore <= :creditMax",
      countQuery =
          "select count(u) from UserAccount u where u.deleted = false"
              + " and u.role <> 'ADMIN'"
              + " and (:nickname = '' or lower(u.nickname) like :nicknameLike)"
              + " and (:college = '' or lower(u.college) like :collegeLike)"
              + " and u.creditScore >= :creditMin and u.creditScore <= :creditMax")
  Page<UserAccount> search(
      @Param("nickname") String nickname,
      @Param("nicknameLike") String nicknameLike,
      @Param("college") String college,
      @Param("collegeLike") String collegeLike,
      @Param("creditMin") int creditMin,
      @Param("creditMax") int creditMax,
      Pageable pageable);
}
