package com.shu.campusbuddy.activity;

import java.util.List;

/**
 * Facts module B publishes for module D. D appends credit ledger rows and sends messages;
 * B never touches the ledger and never updates a score, so RL-02 (a failed notification must
 * not roll back the enrollment) and RL-05 (credit is append-only) hold by construction.
 */
public final class ActivityEvents {

  private ActivityEvents() {}

  public record Marked(long userId, boolean present) {}

  /** Raised after a cancel commits. late means the cancel landed inside the late-cancel window. */
  public record EnrollmentCanceled(long activityId, long userId, boolean late, Long promotedUserId) {}

  /** Raised after an activity is finished with the attendance marks the publisher supplied. */
  public record ActivityFinished(long activityId, long publisherId, List<Marked> records) {}

  /** Raised after an activity is offlined so enrolled users can be told. */
  public record ActivityOfflined(long activityId, long publisherId) {}

  /** Raised after an enrollment is approved or rejected so the applicant can be told. */
  public record EnrollmentAudited(long enrollmentId, long activityId, long userId, String action) {}
}
