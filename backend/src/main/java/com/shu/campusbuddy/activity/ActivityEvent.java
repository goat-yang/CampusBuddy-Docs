package com.shu.campusbuddy.activity;

import java.time.LocalDateTime;

/** D may consume these events with an AFTER_COMMIT listener and a durable business key. */
public record ActivityEvent(Kind kind, long activityId, Long signupId, Long userId,
                            LocalDateTime activityStart, LocalDateTime occurredAt) {
  public enum Kind { GROUPED, OFFLINE, PROMOTED, CANCELED, PRESENT, ABSENT }
}
