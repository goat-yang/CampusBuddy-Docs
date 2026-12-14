package com.shu.campusbuddy.credit;

import java.util.List;

/** Parsed request bodies. Unknown fields are already rejected by Payloads.check. */
final class CreditRequests {

  private CreditRequests() {}

  static final class ReadFlag {
    public Boolean readFlag;
  }

  static final class Subscribe {
    public List<String> templateIds;
  }

  static final class Review {
    public Long activityId;
    public Long toUserId;
    public Integer score;
    public String content;
    public List<String> tags;
  }

  static final class ReportCreate {
    public String targetType;
    public Long targetId;
    public String reasonType;
    public String content;
    public List<String> evidenceUrls;
  }

  static final class AdminActivityAudit {
    public String action;
    public String reason;
  }

  static final class AdminUserStatus {
    public String status;
  }

  static final class AdminCredit {
    public Integer delta;
    public String reason;
  }

  static final class AdminReportAction {
    public String action;
    public String result;
  }
}
