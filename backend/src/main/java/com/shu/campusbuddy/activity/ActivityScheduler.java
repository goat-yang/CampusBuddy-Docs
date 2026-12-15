package com.shu.campusbuddy.activity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "campusbuddy.activity.scheduler-enabled", matchIfMissing = true)
class ActivityScheduler {
  private static final Logger LOG = LoggerFactory.getLogger(ActivityScheduler.class);
  private final ActivityMapper activities;
  private final ActivityLifecycle lifecycle;
  private final ActivityValidator validator;

  ActivityScheduler(ActivityMapper activities, ActivityLifecycle lifecycle, ActivityValidator validator) {
    this.activities = activities;
    this.lifecycle = lifecycle;
    this.validator = validator;
  }

  @Scheduled(fixedDelayString = "${campusbuddy.activity.scan-delay-ms:60000}")
  void scan() {
    long cursor = 0;
    for (;;) {
      var due = activities.due(validator.now(), cursor, 200);
      if (due.isEmpty()) {
        return;
      }
      for (long id : due) {
        try {
          lifecycle.advance(id);
        } catch (RuntimeException ex) {
          LOG.warn("activity lifecycle status=retry");
        }
      }
      cursor = due.getLast();
    }
  }
}
