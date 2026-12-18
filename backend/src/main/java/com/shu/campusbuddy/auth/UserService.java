package com.shu.campusbuddy.auth;

import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.activity.SensitiveGate;
import com.shu.campusbuddy.activity.SignupRepository;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.BeijingTime;
import com.shu.campusbuddy.credit.ReviewRepository;
import java.time.LocalDateTime;
import org.springframework.beans.factory.ObjectProvider;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

  private static final Set<String> CAMPUSES = Set.of("BAOSHAN", "YANCHANG", "JIADING", "OTHER");

  private final UserRepository users;
  private final TagRepository tags;
  private final UserTagRepository links;
  private final SignupRepository signups;
  private final ReviewRepository reviews;
  private final ObjectProvider<SensitiveGate> sensitive;

  public UserService(
      UserRepository users,
      TagRepository tags,
      UserTagRepository links,
      SignupRepository signups,
      ReviewRepository reviews,
      ObjectProvider<SensitiveGate> sensitive) {
    this.users = users;
    this.tags = tags;
    this.links = links;
    this.signups = signups;
    this.reviews = reviews;
    this.sensitive = sensitive;
  }

  public Views.MeView me(long userId) {
    return Views.me(load(userId));
  }

  @Transactional
  public Views.MeView update(long userId, Requests.UpdateMe request) {
    UserAccount user = load(userId);
    String nickname = requiredText(request.nickname, "nickname", 20);
    String bio = optionalText(request.bio, "bio", 200);
    SensitiveGate gate = sensitive.getIfAvailable();
    if (gate != null) {
      gate.check("nickname", nickname);
      gate.check("bio", bio);
    }
    user.setNickname(nickname);
    user.setAvatar(optionalText(request.avatar, "avatar", 512));
    user.setCollege(optionalText(request.college, "college", 64));
    user.setGrade(optionalText(request.grade, "grade", 32));
    user.setMajor(optionalText(request.major, "major", 64));
    user.setCampus(campus(request.campus));
    user.setBio(bio);
    return Views.me(users.save(user));
  }

  @Transactional
  public Views.MeView requestDeletion(long userId) {
    UserAccount user = load(userId);
    if (user.getDeleteRequestTime() == null) {
      user.setDeleteRequestTime(LocalDateTime.now(BeijingTime.ZONE));
      users.save(user);
    }
    return Views.me(user);
  }

  @Transactional
  public Views.MeView cancelDeletion(long userId) {
    UserAccount user = load(userId);
    user.setDeleteRequestTime(null);
    return Views.me(users.save(user));
  }

  @Transactional
  public int purgeExpiredDeletions() {
    LocalDateTime deadline = LocalDateTime.now(BeijingTime.ZONE).minusDays(15);
    int count = 0;
    for (UserAccount user : users.findByDeletedFalseAndDeleteRequestTimeBefore(deadline)) {
      user.setDeleted(true);
      user.setNickname("已注销");
      user.setSchoolEmail(null);
      user.setOpenid(null);
      user.setPhone(null);
      user.setCampusId("d" + user.getId());
      user.setPasswordHash(null);
      user.setBio(null);
      users.save(user);
      count++;
    }
    return count;
  }

  public Views.InterestsView interests(long userId) {
    load(userId);
    return toInterests(links.findByUserIdOrderBySortNoAsc(userId));
  }

  @Transactional
  public Views.InterestsView updateInterests(long userId, List<Long> tagIds) {
    load(userId);
    if (tagIds == null || tagIds.size() < 3 || tagIds.size() > 10) {
      throw ApiException.bad("tagIds", "兴趣标签需要 3 到 10 个");
    }
    if (tagIds.stream().anyMatch(id -> id == null || id <= 0) || new HashSet<>(tagIds).size() != tagIds.size()) {
      throw ApiException.bad("tagIds", "兴趣标签不能重复");
    }
    List<InterestTag> found = tags.findByIdInAndDeletedFalse(tagIds);
    if (found.size() != tagIds.size()) {
      throw ApiException.bad("tagIds", "包含不存在的兴趣标签");
    }
    links.deleteByUserId(userId);
    int sort = 0;
    for (Long tagId : tagIds) {
      UserTagLink link = new UserTagLink();
      link.setUserId(userId);
      link.setTagId(tagId);
      link.setSortNo(sort++);
      link.setCreateTime(BeijingTime.ofInstant(java.time.Instant.now()));
      links.save(link);
    }
    return toInterests(links.findByUserIdOrderBySortNoAsc(userId));
  }

  /** 历史参与只计已确认完成。评价概要来自发给这个人的评价，以及别人对 TA 发起的活动的评价。 */
  public Views.PublicProfileView publicProfile(long userId) {
    UserAccount user = users.findById(userId).filter(row -> !row.isDeleted()).orElseThrow(ApiException::notFound);
    Views.UserBriefView brief = Views.brief(user);
    int history = (int) signups.countByUserIdAndStatus(userId, ActivityVocabulary.DONE);
    List<Object[]> rows = reviews.summaryForUser(userId);
    double avg = 0;
    int count = 0;
    if (!rows.isEmpty() && rows.get(0) != null) {
      Object[] row = rows.get(0);
      avg = row[0] instanceof Number number ? number.doubleValue() : 0;
      count = row[1] instanceof Number number ? number.intValue() : 0;
    }
    return new Views.PublicProfileView(
        brief.id(),
        brief.nickname(),
        brief.avatar(),
        brief.creditScore(),
        brief.creditLevel(),
        brief.college(),
        history,
        new Views.ReviewSummary(avg, count));
  }

  private Views.InterestsView toInterests(List<UserTagLink> rows) {
    if (rows.isEmpty()) {
      return new Views.InterestsView(List.of(), List.of());
    }
    List<Long> ids = rows.stream().map(UserTagLink::getTagId).toList();
    Map<Long, InterestTag> byId =
        tags.findByIdInAndDeletedFalse(ids).stream()
            .collect(Collectors.toMap(InterestTag::getId, Function.identity()));
    List<Views.TagView> views = new ArrayList<>();
    for (Long id : ids) {
      InterestTag tag = byId.get(id);
      if (tag != null) {
        views.add(new Views.TagView(tag.getId(), tag.getName(), tag.getCategory()));
      }
    }
    return new Views.InterestsView(ids, views);
  }

  private UserAccount load(long userId) {
    return users.findById(userId).filter(row -> !row.isDeleted()).orElseThrow(ApiException::notFound);
  }

  private static String requiredText(String value, String field, int max) {
    if (value == null || value.trim().isEmpty()) {
      throw ApiException.bad(field, "缺少 " + field);
    }
    String trimmed = value.trim();
    if (trimmed.codePointCount(0, trimmed.length()) > max) {
      throw ApiException.bad(field, field + " 过长");
    }
    return trimmed;
  }

  private static String optionalText(String value, String field, int max) {
    if (value == null || value.trim().isEmpty()) {
      return null;
    }
    String trimmed = value.trim();
    if (trimmed.codePointCount(0, trimmed.length()) > max) {
      throw ApiException.bad(field, field + " 过长");
    }
    return trimmed;
  }

  private static String campus(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    if (!CAMPUSES.contains(value)) {
      throw ApiException.bad("campus", "campus 不合法");
    }
    return value;
  }
}
