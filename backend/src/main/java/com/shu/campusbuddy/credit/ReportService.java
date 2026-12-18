package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.common.ApiException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Report tickets (contract 38-39, FR-M9). A reporter only ever sees their own ticket; anyone else,
 * including an admin on this user-facing route, gets 40400 so ticket ids do not leak.
 */
@Service
public class ReportService {

  private static final Set<String> TARGET_TYPES = Set.of("ACTIVITY", "USER");
  private static final Set<String> REASON_TYPES =
      Set.of("AD", "HARASS", "FAKE", "DISCRIMINATION", "OTHER");
  private static final int MAX_EVIDENCE = 10;
  private static final int EVIDENCE_MAX = 200;
  private static final int EVIDENCE_JOINED_MAX = 1000;

  private final ReportRepository reports;
  private final ActivityRepository activities;
  private final UserRepository users;
  private final SensitiveWordGate sensitive;
  private final WriteRateLimiter limiter;

  public ReportService(
      ReportRepository reports,
      ActivityRepository activities,
      UserRepository users,
      SensitiveWordGate sensitive,
      WriteRateLimiter limiter) {
    this.reports = reports;
    this.activities = activities;
    this.users = users;
    this.sensitive = sensitive;
    this.limiter = limiter;
  }

  @Transactional
  public CreditViews.ReportView create(long userId, CreditRequests.ReportCreate request) {
    limiter.check(userId, "REPORT");
    String targetType = CreditText.oneOf("targetType", request.targetType, TARGET_TYPES);
    long targetId = CreditText.positive("targetId", request.targetId);
    requireTarget(targetType, targetId);
    String reasonType = CreditText.oneOf("reasonType", request.reasonType, REASON_TYPES);
    String content = CreditText.required(request.content, "content", 500);
    sensitive.check("content", content);
    Report row = new Report();
    row.setReporterId(userId);
    row.setTargetType(targetType);
    row.setTargetId(targetId);
    row.setReasonType(reasonType);
    row.setContent(content);
    row.setEvidenceUrls(evidence(request.evidenceUrls));
    row.setStatus("PENDING");
    reports.save(row);
    return view(row);
  }

  public CreditViews.ReportView mine(long userId, long reportId) {
    Report row =
        reports.findByIdAndReporterIdAndDeletedFalse(reportId, userId).orElseThrow(ApiException::notFound);
    return view(row);
  }

  static CreditViews.ReportView view(Report row) {
    java.time.LocalDateTime created = row.getCreateTime();
    java.time.LocalDateTime due = created == null ? null : created.plusHours(24);
    java.time.LocalDateTime now = java.time.LocalDateTime.now(com.shu.campusbuddy.common.BeijingTime.ZONE);
    boolean handled = row.isClosed();
    Long minutes = null;
    if (handled && created != null && row.getUpdateTime() != null) {
      minutes = java.time.Duration.between(created, row.getUpdateTime()).toMinutes();
    }
    return new CreditViews.ReportView(
        row.getId(),
        row.getTargetType(),
        row.getTargetId(),
        row.getReasonType(),
        row.getStatus(),
        row.getResult(),
        CreditViews.time(created),
        CreditViews.time(due),
        !handled && due != null && now.isAfter(due),
        row.getClaimAdminId() != null,
        minutes);
  }

  private void requireTarget(String targetType, long targetId) {
    if ("ACTIVITY".equals(targetType)) {
      activities
          .findByIdAndDeletedFalse(targetId)
          .orElseThrow(() -> ApiException.bad("targetId", "举报的活动不存在"));
      return;
    }
    users
        .findById(targetId)
        .filter(row -> !row.isDeleted())
        .orElseThrow(() -> ApiException.bad("targetId", "举报的用户不存在"));
  }

  private static String evidence(List<String> urls) {
    if (urls == null || urls.isEmpty()) {
      return null;
    }
    if (urls.size() > MAX_EVIDENCE) {
      throw ApiException.bad("evidenceUrls", "evidenceUrls 最多 " + MAX_EVIDENCE + " 条");
    }
    List<String> cleaned = new ArrayList<>();
    for (String raw : urls) {
      if (raw == null || raw.trim().isEmpty()) {
        throw ApiException.bad("evidenceUrls", "evidenceUrls 不能包含空链接");
      }
      String value = raw.trim();
      if (value.codePointCount(0, value.length()) > EVIDENCE_MAX) {
        throw ApiException.bad("evidenceUrls", "证据链接过长");
      }
      cleaned.add(value);
    }
    String joined = String.join(",", cleaned);
    if (joined.length() > EVIDENCE_JOINED_MAX) {
      throw ApiException.bad("evidenceUrls", "evidenceUrls 过长");
    }
    return joined;
  }
}
