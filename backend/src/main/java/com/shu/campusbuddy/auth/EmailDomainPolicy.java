package com.shu.campusbuddy.auth;

import java.util.Locale;

public final class EmailDomainPolicy {

  private EmailDomainPolicy() {}

  public static boolean allowed(String email) {
    if (email == null) {
      return false;
    }
    String value = email.trim();
    if (value.chars().anyMatch(Character::isWhitespace)) {
      return false;
    }
    int at = value.indexOf('@');
    if (at <= 0 || at != value.lastIndexOf('@') || at >= value.length() - 1) {
      return false;
    }
    String domain = value.substring(at + 1);
    int dot = domain.lastIndexOf('.');
    return dot > 0 && dot < domain.length() - 1 && !domain.contains("..");
  }

  public static String normalize(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }

  public static String domain(String email) {
    int at = email.lastIndexOf('@');
    if (at < 0 || at == email.length() - 1) {
      return "";
    }
    return email.substring(at + 1).toLowerCase(Locale.ROOT);
  }
}
