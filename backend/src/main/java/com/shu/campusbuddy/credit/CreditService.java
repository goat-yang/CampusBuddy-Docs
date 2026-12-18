package com.shu.campusbuddy.credit;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/** Read side of the credit ledger plus GET /credit/rule. */
@Service
public class CreditService {

  private final CreditRecordRepository records;
  private final CreditAppealRepository appeals;
  private final CreditProperties rules;
  private final OpsSettings settings;

  public CreditService(
      CreditRecordRepository records, CreditAppealRepository appeals, CreditProperties rules, OpsSettings settings) {
    this.records = records;
    this.appeals = appeals;
    this.rules = rules;
    this.settings = settings;
  }

  public CreditViews.CreditRule rule() {
    return new CreditViews.CreditRule(
        rules.getInit(),
        rules.getCompleteDelta(),
        rules.getLateCancelDelta(),
        rules.getNoshowDelta(),
        settings.get("ban_publish_below", rules.getBanPublishBelow()),
        settings.get("ban_enroll_below", rules.getBanEnrollBelow()));
  }

  /** Ledger rows, newest first. The list is the audit view; the cached score is never returned here. */
  public CreditViews.Page logs(long userId, int pageNum, int pageSize) {
    long total = records.countByUserIdAndDeletedFalse(userId);
    List<CreditRecord> rows =
        records.findByUserIdAndDeletedFalseOrderByCreateTimeDescIdDesc(
            userId, PageRequest.of(Math.max(0, pageNum - 1), pageSize));
    Set<Long> appealed = new HashSet<>();
    if (!rows.isEmpty()) {
      appealed.addAll(appeals.findRecordIds(rows.stream().map(CreditRecord::getId).toList()));
    }
    List<CreditViews.CreditLog> list =
        rows.stream()
            .map(
                row ->
                    new CreditViews.CreditLog(
                        row.getId(),
                        row.getChangeScore(),
                        row.getBeforeScore(),
                        row.getAfterScore(),
                        row.getReason(),
                        row.getBizType(),
                        CreditViews.time(row.getCreateTime()),
                        appealed.contains(row.getId())))
            .toList();
    return new CreditViews.Page(total, list);
  }
}
