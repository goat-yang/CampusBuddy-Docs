package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.activity.SensitiveGate;
import com.shu.campusbuddy.common.ApiException;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Sensitive word gate backed by t_sensitive_word (FR-M8). The word list is cached and reloaded at
 * most every minute, so a word inserted by operations is live well inside the five minute window
 * the requirement allows. No request ever reads the table on the hot path.
 */
@Component
public class SensitiveWordGate implements SensitiveGate {

  private static final long REFRESH_MS = 60_000L;

  private final SensitiveWordRepository repository;
  private volatile List<String> words = List.of();
  private volatile long loadedAt = 0L;

  public SensitiveWordGate(SensitiveWordRepository repository) {
    this.repository = repository;
  }

  @Override
  public void check(String field, String... texts) {
    List<String> active = activeWords();
    if (active.isEmpty()) {
      return;
    }
    for (String text : texts) {
      if (text == null || text.isBlank()) {
        continue;
      }
      String normalized = text.toLowerCase(Locale.ROOT);
      for (String word : active) {
        if (normalized.contains(word)) {
          throw ApiException.bad(field, "内容包含敏感词");
        }
      }
    }
  }

  /** Reloads the word list immediately. Called by tests that insert a word and by operations. */
  synchronized void refresh() {
    words =
        repository.findByEnabledTrue().stream()
            .map(SensitiveWord::getWord)
            .filter(word -> word != null && !word.isBlank())
            .map(word -> word.trim().toLowerCase(Locale.ROOT))
            .distinct()
            .toList();
    loadedAt = System.currentTimeMillis();
  }

  private List<String> activeWords() {
    if (loadedAt == 0L || System.currentTimeMillis() - loadedAt >= REFRESH_MS) {
      refresh();
    }
    return words;
  }
}
