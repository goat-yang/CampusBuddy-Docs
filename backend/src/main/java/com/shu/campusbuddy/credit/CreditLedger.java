package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.Hashes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only writer of a credit score (RL-05). Every append inserts one immutable
 * t_credit_record row and updates the cached t_user.credit_score column in the same
 * transaction, so no other code path can move a score without leaving a ledger row.
 *
 * <p>The row is written with the effective change after the 0..100 clamp. That keeps the
 * assert-able invariant sum(t_credit_record.change_score) == t_user.credit_score true even when
 * a raise is capped at 100 or a penalty reaches 0. The first append for a user also records an
 * INIT opening balance equal to the cached score, because registration (module A) starts users
 * at 100 without writing a ledger row: without it the ledger would not explain the cached score.
 */
@Service
public class CreditLedger {

  public static final String INIT = "INIT";
  public static final String COMPLETE = "COMPLETE";
  public static final String NOSHOW = "NOSHOW";
  public static final String LATE_CANCEL = "LATE_CANCEL";
  public static final String ADMIN = "ADMIN";

  private static final Logger log = LoggerFactory.getLogger(CreditLedger.class);

  private final CreditRecordRepository records;
  private final CreditUserRepository users;

  public CreditLedger(CreditRecordRepository records, CreditUserRepository users) {
    this.records = records;
    this.users = users;
  }

  /**
   * Appends one ledger row and returns the new cached score. The user row is locked for update so
   * concurrent changes for the same user serialize and before/after scores never lie.
   */
  @Transactional
  public int append(
      long userId, int delta, String bizType, String reason, Long operatorId, String refType, Long refId) {
    long started = System.nanoTime();
    UserAccount user = users.lockById(userId).orElseThrow(ApiException::notFound);
    if (!records.existsByUserId(userId)) {
      int opening = clamp(user.getCreditScore());
      if (opening > 0) {
        insert(userId, opening, 0, opening, "初始信用分", INIT, null, null, null);
      }
    }
    int before = clamp(user.getCreditScore());
    int after = clamp((long) before + delta);
    insert(
        userId,
        after - before,
        before,
        after,
        CreditText.ledgerReason(reason, bizType),
        bizType,
        operatorId,
        refType,
        refId);
    user.setCreditScore(after);
    users.save(user);
    log.debug(
        "stage=credit status=APPENDED uidHash={} durationMs={}",
        Hashes.shortHash(Long.toString(userId)),
        (System.nanoTime() - started) / 1_000_000L);
    return after;
  }

  private void insert(
      long userId,
      int change,
      int before,
      int after,
      String reason,
      String bizType,
      Long operatorId,
      String refType,
      Long refId) {
    CreditRecord row = new CreditRecord();
    row.setUserId(userId);
    row.setChangeScore(change);
    row.setBeforeScore(before);
    row.setAfterScore(after);
    row.setReason(reason);
    row.setBizType(bizType);
    row.setOperatorId(operatorId);
    row.setRefType(refType);
    row.setRefId(refId);
    records.save(row);
  }

  private static int clamp(long score) {
    return (int) Math.max(0L, Math.min(100L, score));
  }
}
