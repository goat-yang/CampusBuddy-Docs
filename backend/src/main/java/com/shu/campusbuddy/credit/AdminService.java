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
import java.util.List;
import java.util.Locale;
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

  public AdminService(
      ActivityRepository activities,
      UserRepository users,
      AdminUserRepository adminUsers,
      ReportRepository reports,
      AdminOpLogRepository opLogs,
      CreditLedger ledger,
      CreditAssembler assembler,
      ObjectMapper mapper) {
    this.activities = activities;
    this.users = users;
    this.adminUsers = adminUsers;
    this.reports = reports;
    this.opLogs = opLogs;
    this.ledger = ledger;
    this.assembler = assembler;
    this.mapper = mapper;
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
    List<CreditViews.Me> list = page.getContent().stream().map(CreditViews::me).toList();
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

  public CreditViews.Page tickets(int pageNum, int pageSize) {
    Page<Report> page =
        reports.findByDeletedFalseOrderByCreateTimeDescIdDesc(
            PageRequest.of(Math.max(0, pageNum - 1), pageSize));
    return new CreditViews.Page(
        page.getTotalElements(), page.getContent().stream().map(ReportService::view).toList());
  }

  @Transactional
  public boolean handleReport(long adminId, long reportId, String action, String result, String ip) {
    CreditText.oneOf("action", action, REPORT_ACTIONS);
    String cleanResult = CreditText.required(result, "result", 500);
    Report row = reports.findByIdAndDeletedFalse(reportId).orElseThrow(ApiException::notFound);
    if ("HANDLED".equals(row.getStatus())) {
      throw ApiException.conflict(40901, "该举报工单已经处理", "status");
    }
    String before = json(node -> node.put("status", row.getStatus()));
    row.setStatus("HANDLED");
    row.setResult(cleanResult);
    row.setHandlerId(adminId);
    reports.save(row);
    String after =
        json(
            node -> {
              node.put("status", "HANDLED");
              node.put("action", action);
            });
    writeLog(adminId, "REPORT", action, Long.toString(reportId), before, after, ip);
    return true;
  }

  public CreditViews.Page logs(int pageNum, int pageSize) {
    Page<AdminOpLog> page =
        opLogs.findAll(
            PageRequest.of(
                Math.max(0, pageNum - 1),
                pageSize,
                Sort.by(Sort.Order.desc("createTime"), Sort.Order.desc("id"))));
    List<CreditViews.AdminLog> list =
        page.getContent().stream()
            .map(
                row ->
                    new CreditViews.AdminLog(
                        row.getAdminId(),
                        row.getModule(),
                        row.getAction(),
                        row.getTarget(),
                        row.getIp(),
                        CreditViews.time(row.getCreateTime())))
            .toList();
    return new CreditViews.Page(page.getTotalElements(), list);
  }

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

  private static String truncate(String value, int max) {
    return value == null || value.length() <= max ? value : value.substring(0, max);
  }
}
