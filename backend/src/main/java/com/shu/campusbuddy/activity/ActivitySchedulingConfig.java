package com.shu.campusbuddy.activity;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Enables scheduling from module B's own configuration so the shared application class stays
 * untouched, and keeps the trigger out of the test profile so tests control the clock.
 */
@Configuration
@EnableScheduling
@Profile("!test")
class ActivitySchedulingConfig {

  private static final Logger log = LoggerFactory.getLogger(ActivitySchedulingConfig.class);

  private final ActivityLifecycle lifecycle;
  private final ActivityReminders reminders;
  private final com.shu.campusbuddy.auth.UserService users;

  ActivitySchedulingConfig(
      ActivityLifecycle lifecycle, ActivityReminders reminders, com.shu.campusbuddy.auth.UserService users) {
    this.lifecycle = lifecycle;
    this.reminders = reminders;
    this.users = users;
  }

  @Scheduled(fixedDelayString = "${campusbuddy.activity.schedule-ms:60000}", initialDelayString = "30000")
  void tick() {
    long started = System.nanoTime();
    try {
      ActivityLifecycle.Report report = lifecycle.advance();
      log.info(
          "lifecycle tick grouped={} ongoing={} finished={} offlined={} durationMs={}",
          report.grouped(),
          report.ongoing(),
          report.finished(),
          report.offlined(),
          Duration.ofNanos(System.nanoTime() - started).toMillis());
      int reminded = reminders.remind();
      int purged = users.purgeExpiredDeletions();
      if (reminded > 0 || purged > 0) {
        log.info("lifecycle extras reminded={} purged={}", reminded, purged);
      }
    } catch (RuntimeException ex) {
      log.warn("lifecycle tick failed {}", ex.getClass().getName());
    }
  }
}
