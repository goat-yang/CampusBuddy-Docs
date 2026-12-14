package com.shu.campusbuddy.credit;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/** Read side of the credit ledger plus GET /credit/rule. */
@Service
public class CreditService {

  private final CreditRecordRepository records;
  private final CreditProperties rules;

  public CreditService(CreditRecordRepository records, CreditProperties rules) {
    this.records = records;
    this.rules = rules;
  }

  public CreditViews.CreditRule rule() {
    return new CreditViews.CreditRule(
        rules.getInit(),
        rules.getCompleteDelta(),
        rules.getLateCancelDelta(),
        rules.getNoshowDelta(),
        rules.getBanPublishBelow(),
        rules.getBanEnrollBelow());
  }

  /** Ledger rows, newest first. The list is the audit view; the cached score is never returned here. */
  public CreditViews.Page logs(long userId, int pageNum, int pageSize) {
    long total = records.countByUserIdAndDeletedFalse(userId);
    List<CreditViews.CreditLog> list =
        records
            .findByUserIdAndDeletedFalseOrderByCreateTimeDescIdDesc(
                userId, PageRequest.of(Math.max(0, pageNum - 1), pageSize))
            .stream()
            .map(
                row ->
                    new CreditViews.CreditLog(
                        row.getId(),
                        row.getChangeScore(),
                        row.getBeforeScore(),
                        row.getAfterScore(),
                        row.getReason(),
                        row.getBizType(),
                        CreditViews.time(row.getCreateTime())))
            .toList();
    return new CreditViews.Page(total, list);
  }
}
