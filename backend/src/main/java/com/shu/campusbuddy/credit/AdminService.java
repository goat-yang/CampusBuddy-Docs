package com.shu.campusbuddy.credit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shu.campusbuddy.activity.Activity;
import com.shu.campusbuddy.activity.ActivityRepository;
import com.shu.campusbuddy.activity.ActivityVocabulary;
import com.shu.campusbuddy.auth.UserAccount;
import com.shu.campusbuddy.auth.UserRepository;
import com.shu.campusbuddy.common.ApiException;
import com.shu.campusbuddy.common.BeijingTime;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin operations (contract 40-42 except the recommendation config owned by C): activity audit,
 * user search, ban status, manual credit change, report handling and the operation log.
 *
 * <p>Every state change writes one t_admin_op_log row with before/after JSON, so "who changed what"
 * is answerable from the database. Manual credit goes through CreditLedger, never a raw UPDATE.
 */
@Service
public class AdminService {

  private static final Set<String> USER_STATUSES =
      Set.of("NORMAL", "BANNED_PUBLISH", "BANNED_ENROLL", "BANNED_ALL");
  private static final Set<String> AUDIT_ACTIONS = Set.of("PASS", "REJECT");
  private static final Set<String> REPORT_ACTIONS = Set.of("CONFIRM", "DENY");

  private static final Set<String> REPORT_STATUSES =
      Set.of("PENDING", "PROCESSING", "CONFIRMED", "DENIED", "HANDLED");
  private static final int FILTER_MAX = 64;
  private static final int JSON_MAX = 2000;

  private final ActivityRepository activities;
  private final UserRepository users;
  private final AdminUserRepository adminUsers;
  private final ReportRepository reports;
  private final AdminOpLogRepository opLogs;
  private final CreditLedger ledger;
  private final CreditAssembler assembler;
  private final ObjectMapper mapper;
  private final CreditAppealRepository appeals;
  private final CreditRecordRepository creditRecords;
  private final OpsSettings settings;
  private final com.shu.campusbuddy.activity.ActivityPolicy policy;

  public AdminService(
      ActivityRepository activities,
      UserRepository users,
      AdminUserRepository adminUsers,
      ReportRepository reports,
      AdminOpLogRepository opLogs,
      CreditLedger ledger,
      CreditAssembler assembler,
      ObjectMapper mapper,
      CreditAppealRepository appeals,
      CreditRecordRepository creditRecords,
      OpsSettings settings,
      com.shu.campusbuddy.activity.ActivityPolicy policy) {
    this.activities = activities;
    this.users = users;
    this.adminUsers = adminUsers;
    this.reports = reports;
    this.opLogs = opLogs;
    this.ledger = ledger;
    this.assembler = assembler;
    this.mapper = mapper;
    this.appeals = appeals;
    this.creditRecords = creditRecords;
    this.settings = settings;
    this.policy = policy;
  }

  /** Oldest pending activity first so the audit queue is processed in submission order. */
  public CreditViews.Page pending(int pageNum, int pageSize) {
    Specification<Activity> pending =
        (root, query, cb) ->
            cb.and(
                cb.equal(root.get("deleted"), Boolean.FALSE),
                cb.equal(root.get("status"), ActivityVocabulary.PENDING));
    Page<Activity> page =
        activities.findAll(
            pending,
            PageRequest.of(
                Math.max(0, pageNum - 1), pageSize, Sort.by(Sort.Direction.ASC, "createTime")));
    return new CreditViews.Page(page.getTotalElements(), assembler.details(page.getContent()));
  }

  @Transactional
  public CreditViews.StatusChange audit(
      long adminId, long activityId, String action, String reason, String ip) {
    CreditText.oneOf("action", action, AUDIT_ACTIONS);
    Activity activity = activities.findByIdAndDeletedFalse(activityId).orElseThrow(ApiException::notFound);
    if (!ActivityVocabulary.PENDING.equals(activity.getStatus())) {
      throw ApiException.conflict(40901, "只有待审核的活动可以审核", "status");
    }
    String before = json(node -> node.put("status", activity.getStatus()));
    String rejectReason = CreditText.optional(reason, "reason", 200);
    if ("PASS".equals(action)) {
      // There is no PUBLISHED state: a passed audit becomes SIGNUP so it is immediately joinable.
      activity.setStatus(ActivityVocabulary.SIGNUP);
    } else {
      activity.setStatus(ActivityVocabulary.REJECTED);
      activity.setRejectReason(rejectReason);
    }
    activity.setAuditAdminId(adminId);
    activity.setAuditTime(LocalDateTime.now(BeijingTime.ZONE));
    Activity saved = activities.save(activity);
    String after =
        json(
            node -> {
              node.put("status", saved.getStatus());
              if (rejectReason != null) {
                node.put("reason", rejectReason);
              }
            });
    writeLog(
        adminId,
        "ACTIVITY",
        "PASS".equals(action) ? "AUDIT_PASS" : "AUDIT_REJECT",
        Long.toString(activityId),
        before,
        after,
        ip);
    return new CreditViews.StatusChange(saved.getId(), saved.getStatus());
  }

  public CreditViews.Page users(
      String nickname, String college, Integer creditMin, Integer creditMax, int pageNum, int pageSize) {
    String nick = nickname == null ? "" : nickname.trim();
    String coll = college == null ? "" : college.trim();
    if (nick.codePointCount(0, nick.length()) > FILTER_MAX) {
      throw ApiException.bad("nickname", "nickname 过长");
    }
    if (coll.codePointCount(0, coll.length()) > FILTER_MAX) {
      throw ApiException.bad("college", "college 过长");
    }
    int min = creditMin == null ? 0 : creditMin;
    int max = creditMax == null ? 100 : creditMax;
    if (min < 0 || min > 100) {
      throw ApiException.bad("creditMin", "creditMin 需要在 0 到 100 之间");
    }
    if (max < 0 || max > 100) {
      throw ApiException.bad("creditMax", "creditMax 需要在 0 到 100 之间");
    }
    if (min > max) {
      throw ApiException.bad("creditMin", "creditMin 不能大于 creditMax");
    }
    Page<UserAccount> page =
        adminUsers.search(
            nick,
            "%" + nick.toLowerCase(Locale.ROOT) + "%",
            coll,
            "%" + coll.toLowerCase(Locale.ROOT) + "%",
            min,
            max,
            PageRequest.of(
                Math.max(0, pageNum - 1), pageSize, Sort.by(Sort.Direction.DESC, "id")));
    List<CreditViews.AdminUser> list = page.getContent().stream().map(CreditViews::adminUser).toList();
    return new CreditViews.Page(page.getTotalElements(), list);
  }

  @Transactional
  public boolean status(long adminId, long userId, String status, String ip) {
    CreditText.oneOf("status", status, USER_STATUSES);
    UserAccount user =
        users.findById(userId).filter(row -> !row.isDeleted()).orElseThrow(ApiException::notFound);
    String before = json(node -> node.put("accountStatus", user.getAccountStatus()));
    if (!status.equals(user.getAccountStatus())) {
      user.setAccountStatus(status);
      users.save(user);
    }
    writeLog(adminId, "USER", "STATUS", Long.toString(userId), before, json(node -> node.put("accountStatus", status)), ip);
    return true;
  }

  @Transactional
  public boolean credit(long adminId, long userId, int delta, String reason, String ip) {
    String cleanReason = CreditText.required(reason, "reason", 100);
    if (cleanReason.codePointCount(0, cleanReason.length()) < 2) {
      throw ApiException.bad("reason", "reason 至少 2 个字，请说明调分原因");
    }
    UserAccount user =
        users.findById(userId).filter(row -> !row.isDeleted()).orElseThrow(ApiException::notFound);
    String before = json(node -> node.put("creditScore", user.getCreditScore()));
    int after = ledger.append(userId, delta, CreditLedger.ADMIN, cleanReason, adminId, null, null);
    writeLog(adminId, "USER", "CREDIT", Long.toString(userId), before, json(node -> node.put("creditScore", after)), ip);
    return true;
  }

  public CreditViews.Page tickets(String status, int pageNum, int pageSize) {
    PageRequest page = PageRequest.of(Math.max(0, pageNum - 1), pageSize);
    String filter = status == null ? "" : status.trim();
    Page<Report> rows;
    if (filter.isEmpty()) {
      rows = reports.findByDeletedFalseOrderByCreateTimeDescIdDesc(page);
    } else {
      if (!REPORT_STATUSES.contains(filter)) {
        throw ApiException.bad("status", "status 不正确");
      }
      rows = reports.findByDeletedFalseAndStatusOrderByCreateTimeDescIdDesc(filter, page);
    }
    return new CreditViews.Page(
        rows.getTotalElements(), rows.getContent().stream().map(ReportService::view).toList());
  }

  @Transactional
  public boolean handleReport(long adminId, long reportId, String action, String result, String ip) {
    CreditText.oneOf("action", action, REPORT_ACTIONS);
    String cleanResult = CreditText.required(result, "result", 500);
    Report row = reports.findByIdAndDeletedFalse(reportId).orElseThrow(ApiException::notFound);
    if (row.isClosed()) {
      throw ApiException.conflict(40901, "该举报工单已经处理", "status");
    }
    String next = "CONFIRM".equals(action) ? "CONFIRMED" : "DENIED";
    String before = json(node -> node.put("status", row.getStatus()));
    row.setStatus(next);
    row.setResult(cleanResult);
    row.setHandlerId(adminId);
    reports.save(row);
    String after =
        json(
            node -> {
              node.put("status", next);
              node.put("action", action);
            });
    writeLog(adminId, "REPORT", action, Long.toString(reportId), before, after, ip);
    return true;
  }

  public java.util.Map<String, Object> reportSummary() {
    LocalDateTime deadline = LocalDateTime.now(BeijingTime.ZONE).minusHours(24);
    long open = reports.countOpen();
    long overdue = reports.countOverdue(deadline);
    long minutes = 0;
    long counted = 0;
    for (Object[] span : reports.handledSpans()) {
      LocalDateTime created = asTime(span[0]);
      LocalDateTime updated = asTime(span[1]);
      if (created != null && updated != null) {
        minutes += java.time.Duration.between(created, updated).toMinutes();
        counted++;
      }
    }
    java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
    out.put("open", open);
    out.put("overdue", overdue);
    out.put("avgHandleMinutes", counted == 0 ? null : Math.round(minutes * 1.0 / counted));
    return out;
  }

  @Transactional
  public boolean claimReport(long adminId, long reportId, String ip) {
    Report row = reports.findByIdAndDeletedFalse(reportId).orElseThrow(ApiException::notFound);
    if (row.isClosed()) {
      throw ApiException.conflict(40901, "该举报工单已经处理", "status");
    }
    if (row.getClaimAdminId() != null && !row.getClaimAdminId().equals(adminId)) {
      throw ApiException.conflict(40901, "这张工单已经有人认领", "claim");
    }
    if ("PENDING".equals(row.getStatus())) {
      row.setStatus("PROCESSING");
    }
    row.setClaimAdminId(adminId);
    row.setClaimTime(LocalDateTime.now(BeijingTime.ZONE));
    reports.save(row);
    writeLog(adminId, "REPORT", "CLAIM", Long.toString(reportId), null, json(node -> node.put("claim", adminId)), ip);
    return true;
  }

  public CreditViews.Page appeals(String status, int pageNum, int pageSize) {
    Page<CreditAppeal> page =
        status == null || status.isBlank()
            ? appeals.findAllByOrderByCreateTimeDescIdDesc(PageRequest.of(Math.max(0, pageNum - 1), pageSize))
            : appeals.findByStatusOrderByCreateTimeAscIdAsc(
                status, PageRequest.of(Math.max(0, pageNum - 1), pageSize));
    return new CreditViews.Page(
        page.getTotalElements(),
        page.getContent().stream()
            .map(
                row ->
                    java.util.Map.of(
                        "id", row.getId(),
                        "userId", row.getUserId(),
                        "recordId", row.getRecordId(),
                        "reason", row.getReason(),
                        "status", row.getStatus(),
                        "result", row.getResult() == null ? "" : row.getResult(),
                        "createTime", CreditViews.time(row.getCreateTime())))
            .toList());
  }

  @Transactional
  public boolean decideAppeal(long adminId, long appealId, String action, String result, String ip) {
    CreditText.oneOf("action", action, Set.of("UPHOLD", "REJECT"));
    String clean = CreditText.required(result, "result", 200);
    CreditAppeal appeal = appeals.findById(appealId).orElseThrow(ApiException::notFound);
    if (!"PENDING".equals(appeal.getStatus())) {
      throw ApiException.conflict(40901, "这张申诉已经处理", "status");
    }
    CreditRecord record =
        creditRecords.findById(appeal.getRecordId()).orElseThrow(ApiException::notFound);
    if ("UPHOLD".equals(action)) {
      int reverse = -record.getChangeScore();
      if (reverse == 0) {
        throw ApiException.bad("recordId", "这条流水没有可冲正的分值");
      }
      ledger.append(
          appeal.getUserId(), reverse, "APPEAL", "申诉成立：" + clean, adminId, "CREDIT_RECORD", record.getId());
      appeal.setStatus("UPHELD");
    } else {
      appeal.setStatus("REJECTED");
    }
    appeal.setResult(clean);
    appeal.setHandlerId(adminId);
    appeals.save(appeal);
    writeLog(adminId, "APPEAL", action, Long.toString(appealId), null, json(node -> node.put("status", appeal.getStatus())), ip);
    return true;
  }

  public java.util.Map<String, Integer> opsSettings() {
    return settings.snapshot(
        policy.getDailyPublishLimit(),
        policy.getClubDailyPublishLimit(),
        policy.getBanPublishBelow(),
        policy.getBanEnrollBelow(),
        policy.getRemindMinutes());
  }

  @Transactional
  public java.util.Map<String, Integer> saveOpsSettings(long adminId, java.util.Map<String, Integer> incoming, String ip) {
    putSetting(incoming, "dailyPublishLimit", "daily_publish_limit", 1, 20);
    putSetting(incoming, "clubDailyPublishLimit", "club_daily_publish_limit", 1, 50);
    putSetting(incoming, "banPublishBelow", "ban_publish_below", 0, 100);
    putSetting(incoming, "banEnrollBelow", "ban_enroll_below", 0, 100);
    putSetting(incoming, "remindMinutes", "remind_minutes", 5, 180);
    writeLog(adminId, "OPS", "SETTINGS", "ops", null, json(node -> incoming.forEach(node::put)), ip);
    return opsSettings();
  }

  private void putSetting(java.util.Map<String, Integer> incoming, String name, String key, int min, int max) {
    Integer value = incoming.get(name);
    if (value == null) {
      return;
    }
    if (value < min || value > max) {
      throw ApiException.bad(name, name + " 需要在 " + min + " 到 " + max);
    }
    settings.put(key, value);
  }

  @Transactional
  public boolean assignRole(long adminId, long userId, String role, String ip) {
    CreditText.oneOf("role", role, Set.of("USER", "CLUB", "REVIEWER", "SUPER"));
    if (adminId == userId) {
      throw ApiException.forbidden("不能修改自己的角色", "role");
    }
    UserAccount user = users.findById(userId).filter(row -> !row.isDeleted()).orElseThrow(ApiException::notFound);
    if ("ADMIN".equals(user.getRole())) {
      throw ApiException.forbidden("现有管理员账号保持原角色", "role");
    }
    String before = user.getRole();
    user.setRole(role);
    users.save(user);
    writeLog(adminId, "USER", "ROLE", Long.toString(userId), json(node -> node.put("role", before)), json(node -> node.put("role", role)), ip);
    return true;
  }

  public CreditViews.Page logs(int pageNum, int pageSize) {
    Page<AdminOpLog> page =
        opLogs.findAll(
            PageRequest.of(
                Math.max(0, pageNum - 1),
                pageSize,
                Sort.by(Sort.Order.desc("createTime"), Sort.Order.desc("id"))));
    List<AdminOpLog> rows = page.getContent();
    LogNames names = logNames(rows);
    List<CreditViews.AdminLog> list = new ArrayList<>(rows.size());
    for (AdminOpLog row : rows) {
      list.add(
          new CreditViews.AdminLog(
              row.getAdminId(),
              row.getModule(),
              row.getAction(),
              row.getTarget(),
              row.getIp(),
              CreditViews.time(row.getCreateTime()),
              personName(names.people.get(row.getAdminId()), "管理员 " + row.getAdminId()),
              targetText(row, names)));
    }
    return new CreditViews.Page(page.getTotalElements(), list);
  }

  /** Resolves the ids already stored on old rows, so the log stays readable without rewriting history. */
  private LogNames logNames(List<AdminOpLog> rows) {
    Set<Long> userIds = new HashSet<>();
    Set<Long> activityIds = new HashSet<>();
    Set<Long> reportIds = new HashSet<>();
    for (AdminOpLog row : rows) {
      if (row.getAdminId() != null) {
        userIds.add(row.getAdminId());
      }
      Long targetId = parseId(row.getTarget());
      if (targetId == null) {
        continue;
      }
      switch (row.getModule() == null ? "" : row.getModule()) {
        case "ACTIVITY" -> activityIds.add(targetId);
        case "USER" -> userIds.add(targetId);
        case "REPORT" -> reportIds.add(targetId);
        default -> {}
      }
    }
    Map<Long, Report> reportById = new HashMap<>();
    if (!reportIds.isEmpty()) {
      reports.findAllById(reportIds).forEach(report -> reportById.put(report.getId(), report));
    }
    for (Report report : reportById.values()) {
      if (report.getTargetId() == null) {
        continue;
      }
      if ("ACTIVITY".equals(report.getTargetType())) {
        activityIds.add(report.getTargetId());
      } else if ("USER".equals(report.getTargetType())) {
        userIds.add(report.getTargetId());
      }
    }
    Map<Long, Activity> activityById = new HashMap<>();
    if (!activityIds.isEmpty()) {
      activities.findAllById(activityIds).forEach(activity -> activityById.put(activity.getId(), activity));
    }
    for (Activity activity : activityById.values()) {
      if (activity.getPublisherId() != null) {
        userIds.add(activity.getPublisherId());
      }
    }
    Map<Long, UserAccount> people = new HashMap<>();
    if (!userIds.isEmpty()) {
      users.findAllById(userIds).forEach(user -> people.put(user.getId(), user));
    }
    return new LogNames(people, activityById, reportById);
  }

  private String targetText(AdminOpLog row, LogNames names) {
    Long targetId = parseId(row.getTarget());
    String module = row.getModule() == null ? "" : row.getModule();
    if (targetId == null) {
      return row.getTarget();
    }
    return switch (module) {
      case "ACTIVITY" -> activityText(names.activities.get(targetId), names.people, "活动 " + targetId);
      case "USER" -> personName(names.people.get(targetId), "用户 " + targetId);
      case "REPORT" -> reportText(names.reports.get(targetId), names, targetId);
      default -> row.getTarget();
    };
  }

  private String reportText(Report report, LogNames names, long reportId) {
    if (report == null) {
      return "举报 " + reportId;
    }
    if ("ACTIVITY".equals(report.getTargetType())) {
      return "举报" + activityText(names.activities.get(report.getTargetId()), names.people, "活动 " + report.getTargetId());
    }
    if ("USER".equals(report.getTargetType())) {
      return "举报用户 " + personName(names.people.get(report.getTargetId()), "用户 " + report.getTargetId());
    }
    return "举报 " + reportId;
  }

  private static String activityText(Activity activity, Map<Long, UserAccount> people, String fallback) {
    if (activity == null || activity.getTitle() == null || activity.getTitle().isBlank()) {
      return fallback;
    }
    String publisher = personName(people.get(activity.getPublisherId()), "未知");
    return "《" + activity.getTitle() + "》· 发起人 " + publisher;
  }

  private static String personName(UserAccount user, String fallback) {
    if (user == null || user.getNickname() == null || user.getNickname().isBlank()) {
      return fallback;
    }
    String college = user.getCollege();
    if (college == null || college.isBlank()) {
      return user.getNickname();
    }
    return user.getNickname() + " · " + college;
  }

  private static Long parseId(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return Long.valueOf(raw.trim());
    } catch (NumberFormatException ex) {
      return null;
    }
  }

  private record LogNames(
      Map<Long, UserAccount> people, Map<Long, Activity> activities, Map<Long, Report> reports) {}

  private void writeLog(
      long adminId, String module, String action, String target, String before, String after, String ip) {
    AdminOpLog row = new AdminOpLog();
    row.setAdminId(adminId);
    row.setModule(module);
    row.setAction(action);
    row.setTarget(target);
    row.setBeforeJson(before);
    row.setAfterJson(after);
    row.setIp(ip == null || ip.isBlank() ? "-" : truncate(ip, 64));
    opLogs.save(row);
  }

  private String json(Consumer<ObjectNode> fill) {
    ObjectNode node = mapper.createObjectNode();
    fill.accept(node);
    return truncate(node.toString(), JSON_MAX);
  }

  @Transactional
  public java.util.Map<String, Object> requestAppeal(long userId, long recordId, String reason) {
    String clean = CreditText.required(reason, "reason", 200);
    if (clean.codePointCount(0, clean.length()) < 2) {
      throw ApiException.bad("reason", "reason 至少 2 个字");
    }
    CreditRecord record =
        creditRecords.findById(recordId).filter(row -> !row.isDeleted()).orElseThrow(ApiException::notFound);
    if (!java.util.Objects.equals(record.getUserId(), userId)) {
      throw ApiException.notFound();
    }
    if (record.getChangeScore() >= 0) {
      throw ApiException.bad("recordId", "只能对扣分记录申诉");
    }
    if (appeals.existsByRecordId(recordId)) {
      throw ApiException.conflict(40901, "这条扣分已经申诉过", "recordId");
    }
    CreditAppeal appeal = new CreditAppeal();
    appeal.setUserId(userId);
    appeal.setRecordId(recordId);
    appeal.setReason(clean);
    appeal.setStatus("PENDING");
    CreditAppeal saved = appeals.save(appeal);
    return java.util.Map.of("id", saved.getId(), "status", saved.getStatus());
  }

  private static LocalDateTime asTime(Object value) {
    if (value instanceof LocalDateTime time) {
      return time;
    }
    if (value instanceof java.sql.Timestamp timestamp) {
      return timestamp.toLocalDateTime();
    }
    return null;
  }

  private static String truncate(String value, int max) {
    return value == null || value.length() <= max ? value : value.substring(0, max);
  }
}
