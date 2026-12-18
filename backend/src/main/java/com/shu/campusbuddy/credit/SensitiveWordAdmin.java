package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.common.ApiException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 后台增删敏感词。停用后一分钟内的缓存刷新会生效。 */
@Service
public class SensitiveWordAdmin {

  private final SensitiveWordRepository words;
  private final SensitiveWordGate gate;

  public SensitiveWordAdmin(SensitiveWordRepository words, SensitiveWordGate gate) {
    this.words = words;
    this.gate = gate;
  }

  public List<Word> list() {
    return words.findAll().stream()
        .map(row -> new Word(row.getId(), row.getWord(), row.getCategory(), row.isEnabled()))
        .toList();
  }

  @Transactional
  public Word add(String raw) {
    String word = raw == null ? "" : raw.trim();
    int length = word.codePointCount(0, word.length());
    if (length < 2 || length > 16) {
      throw ApiException.bad("word", "敏感词需要 2 到 16 个字");
    }
    SensitiveWord row = new SensitiveWord();
    row.setWord(word);
    row.setCategory("OTHER");
    row.setEnabled(true);
    SensitiveWord saved = words.save(row);
    gate.refresh();
    return new Word(saved.getId(), saved.getWord(), saved.getCategory(), saved.isEnabled());
  }

  @Transactional
  public boolean disable(long id) {
    SensitiveWord row = words.findById(id).orElseThrow(ApiException::notFound);
    row.setEnabled(false);
    words.save(row);
    gate.refresh();
    return true;
  }

  public record Word(long id, String word, String category, boolean enabled) {}
}
