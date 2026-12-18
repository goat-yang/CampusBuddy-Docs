package com.shu.campusbuddy.activity;

/**
 * Port for the sensitive-word check that module D owns (FR-M8, docs/17 W5). B calls this before
 * an activity is created or edited. While no implementation is registered the check is a no-op,
 * so module B keeps compiling and D can plug the word list in later without touching B.
 */
public interface SensitiveGate {

  /** Throws 40001 naming the offending field when one of the texts hits the word list. */
  void check(String field, String... texts);
}
