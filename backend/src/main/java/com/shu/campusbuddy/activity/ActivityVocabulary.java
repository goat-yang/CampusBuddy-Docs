package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.common.ApiException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

/** Field values that the OpenAPI contract fixes. Both request checks and views read them here. */
public final class ActivityVocabulary {

  public static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  public static final Set<String> TYPES =
      Set.of(
          "MEAL",
          "SPORT",
          "STUDY",
          "TRIP",
          "CONTEST",
          "FUN",
          "LECTURE",
          "CLUB",
          "GAME",
          "MUSIC",
          "VOLUNTEER",
          "OTHER");

  public static final Set<String> CAMPUSES = Set.of("BAOSHAN", "YANCHANG", "JIADING", "OTHER");

  public static final Set<String> WRITABLE_STATUSES = Set.of("DRAFT", "PENDING");

  public static final String DRAFT = "DRAFT";
  public static final String PENDING = "PENDING";
  public static final String REJECTED = "REJECTED";
  public static final String SIGNUP = "SIGNUP";
  public static final String GROUPED = "GROUPED";
  public static final String ONGOING = "ONGOING";
  public static final String FINISHED = "FINISHED";
  public static final String OFFLINE = "OFFLINE";

  /** Activities that are visible in public lists and can still be joined. */
  public static final Set<String> PUBLIC_STATUSES = Set.of(SIGNUP, GROUPED);

  /** Activities that still have a live commitment attached to them. */
  public static final Set<String> LIVE_STATUSES = Set.of(SIGNUP, GROUPED, ONGOING);

  public static final String APPLYING = "APPLYING";
  public static final String APPROVED = "APPROVED";
  public static final String WAITLIST = "WAITLIST";
  public static final String ENROLL_REJECTED = "REJECTED";
  public static final String CANCELED = "CANCELED";
  public static final String NOSHOW = "NOSHOW";
  public static final String DONE = "DONE";
  public static final String UNSETTLED = "UNSETTLED";

  /**
   * The publisher holds one seat without a signup row. maxNum and minNum both include that
   * seat, so a raw signup count has to be passed through here before it is compared or shown.
   */
  public static int withPublisher(int signupSeats) {
    return Math.max(0, signupSeats) + 1;
  }

  /**
   * Statuses that hold a seat. APPLYING only exists when needConfirm is on and does not
   * hold one; WAITLIST waits behind the seats. UNSETTLED holds the seat it already had.
   */
  public static final Set<String> OCCUPYING = Set.of(APPROVED, DONE, NOSHOW, UNSETTLED);

  public static final List<String> TIME_RANGES = List.of("tonight", "tomorrow", "week", "custom");
  public static final List<String> SORTS = List.of("time", "hot", "credit", "distance");

  private ActivityVocabulary() {}

  public static LocalDateTime parseTime(String field, String value) {
    if (value == null || value.isBlank()) {
      throw ApiException.bad(field, "缺少 " + field);
    }
    try {
      return LocalDateTime.parse(value.trim(), TIME_FORMAT);
    } catch (DateTimeParseException ex) {
      throw ApiException.bad(field, field + " 必须是 yyyy-MM-dd HH:mm:ss");
    }
  }

  public static String formatTime(LocalDateTime value) {
    return value == null ? null : value.format(TIME_FORMAT);
  }

  public static String oneOf(String field, String value, Set<String> allowed) {
    if (value == null || !allowed.contains(value)) {
      throw ApiException.bad(field, field + " 不合法");
    }
    return value;
  }

  public static String campus(String field, String value) {
    return oneOf(field, value, CAMPUSES);
  }

  public static String type(String field, String value) {
    return oneOf(field, value, TYPES);
  }

  public static boolean isPublic(String status) {
    return PUBLIC_STATUSES.contains(status);
  }
}
