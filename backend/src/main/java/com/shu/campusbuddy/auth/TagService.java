package com.shu.campusbuddy.auth;

import com.shu.campusbuddy.common.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Preset tags stay in the seed data. A custom name becomes a real tag row so activities can store its id. */
@Service
public class TagService {

  private static final String NAME_PATTERN = "[\\p{IsHan}A-Za-z0-9]{2,8}";

  private final TagRepository tags;

  public TagService(TagRepository tags) {
    this.tags = tags;
  }

  @Transactional
  public Views.TagView resolve(String raw) {
    String name = raw == null ? "" : raw.trim();
    if (!name.matches(NAME_PATTERN)) {
      throw ApiException.bad("name", "标签需要 2 到 8 个汉字、字母或数字");
    }
    InterestTag existing = tags.findFirstByNameAndDeletedFalseOrderByIdAsc(name).orElse(null);
    if (existing != null) {
      return view(existing);
    }
    return view(tags.save(InterestTag.create(name, "OTHER")));
  }

  private static Views.TagView view(InterestTag tag) {
    return new Views.TagView(tag.getId(), tag.getName(), tag.getCategory());
  }
}
