package com.shu.campusbuddy.credit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies one ledger row in its own transaction. After-commit listeners run while the completed
 * transaction's resources are still bound, so a plain REQUIRED append would join a transaction that
 * has already committed and the row would never be flushed. REQUIRES_NEW suspends it and commits
 * the append independently; one failed row also cannot mark the other attendance marks rollback-only.
 */
@Service
public class CreditPostCommit {

  private final CreditLedger ledger;

  public CreditPostCommit(CreditLedger ledger) {
    this.ledger = ledger;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void append(long userId, int delta, String bizType, String reason, String refType, long refId) {
    ledger.append(userId, delta, bizType, reason, null, refType, refId);
  }
}
