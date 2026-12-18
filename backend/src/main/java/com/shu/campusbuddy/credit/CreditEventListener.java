package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.activity.ActivityEvents;
import com.shu.campusbuddy.common.Hashes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Turns module B's facts into credit ledger rows (FR-M7, RL-02, RL-05).
 *
 * <p>Both methods run only after the enrollment/attendance transaction has committed and they
 * swallow their own failures, so a broken ledger append can never roll back a signup. An omitted
 * attendance mark never reaches this listener as present: module B only publishes Marked rows it
 * actually marked, which is what keeps UNSETTLED free of +2 and -10.
 */
@Component
public class CreditEventListener {

  private static final Logger log = LoggerFactory.getLogger(CreditEventListener.class);

  private final CreditPostCommit writer;
  private final CreditProperties rules;

  public CreditEventListener(CreditPostCommit writer, CreditProperties rules) {
    this.writer = writer;
    this.rules = rules;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onActivityFinished(ActivityEvents.ActivityFinished event) {
    long started = System.nanoTime();
    for (ActivityEvents.Marked marked : event.records()) {
      long rowStarted = System.nanoTime();
      try {
        boolean present = marked.present();
        writer.append(
            marked.userId(),
            present ? rules.getCompleteDelta() : rules.getNoshowDelta(),
            present ? CreditLedger.COMPLETE : CreditLedger.NOSHOW,
            present ? "完成活动，信用分增加" : "报名后未到场，信用分扣减",
            "ACTIVITY",
            event.activityId());
      } catch (RuntimeException ignored) {
        // One bad row must not skip credit for the remaining attendance marks.
        log.warn(
            "stage=credit.finish status=FAILED uidHash={} durationMs={}",
            Hashes.shortHash(Long.toString(marked.userId())),
            (System.nanoTime() - rowStarted) / 1_000_000L);
      }
    }
    log.debug(
        "stage=credit.finish status=OK durationMs={}", (System.nanoTime() - started) / 1_000_000L);
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onEnrollmentCanceled(ActivityEvents.EnrollmentCanceled event) {
    if (!event.late()) {
      return;
    }
    long started = System.nanoTime();
    try {
      writer.append(
          event.userId(),
          rules.getLateCancelDelta(),
          CreditLedger.LATE_CANCEL,
          "临近开始取消报名，信用分扣减",
          "ACTIVITY",
          event.activityId());
    } catch (RuntimeException ignored) {
      log.warn(
          "stage=credit.lateCancel status=FAILED uidHash={} durationMs={}",
          Hashes.shortHash(Long.toString(event.userId())),
          (System.nanoTime() - started) / 1_000_000L);
    }
  }
}
