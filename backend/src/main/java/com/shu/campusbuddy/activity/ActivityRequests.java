package com.shu.campusbuddy.activity;

import java.util.List;

/** Parsed request bodies. Unknown fields are rejected before this point by Payloads.check. */
final class ActivityRequests {

  private ActivityRequests() {}

  static final class Write {
    public String title;
    public String type;
    public List<Long> tagIds;
    public String description;
    public String campus;
    public String place;
    public String placeNote;
    public String startTime;
    public String endTime;
    public String enrollDeadline;
    public Integer minNum;
    public Integer maxNum;
    public List<String> imageUrls;
    public Boolean needConfirm;
    public Boolean allowWaitlist;
    public String status;
  }

  static final class Offline {
    public String reason;
  }

  static final class Enroll {
    public String applyMsg;
  }

  static final class Audit {
    public String action;
    public String reason;
  }

  static final class Sign {
    public String token;
  }

  static final class Finish {
    public List<Record> records;
  }

  static final class Record {
    public Long userId;
    public Boolean present;
  }
}
