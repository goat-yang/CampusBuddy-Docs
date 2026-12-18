package com.shu.campusbuddy.credit;

import com.shu.campusbuddy.common.ApiException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Station messages (FR-M6). Rows are created by the after-commit listeners, never by the caller's
 * transaction, so a message problem cannot roll back an enrollment or an audit.
 */
@Service
public class NotificationService {

  private static final int MAX_TEMPLATES = 50;
  private static final int TEMPLATE_MAX = 64;
  private static final int TEMPLATE_IDS_MAX = 512;

  private final UserMessageRepository messages;
  private final SubscribeLogRepository subscriptions;

  public NotificationService(UserMessageRepository messages, SubscribeLogRepository subscriptions) {
    this.messages = messages;
    this.subscriptions = subscriptions;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void create(long userId, String type, String title, String content, Long bizId) {
    UserMessage row = new UserMessage();
    row.setUserId(userId);
    row.setMsgType(type);
    row.setTitle(title);
    row.setContent(content);
    row.setBizId(bizId);
    messages.save(row);
  }

  public CreditViews.NotificationPage page(long userId, int pageNum, int pageSize) {
    long total = messages.countByUserIdAndDeletedFalse(userId);
    long unread = messages.countByUserIdAndReadFlagFalseAndDeletedFalse(userId);
    List<CreditViews.Notification> list =
        messages
            .findByUserIdAndDeletedFalseOrderByCreateTimeDescIdDesc(
                userId, PageRequest.of(Math.max(0, pageNum - 1), pageSize))
            .stream()
            .map(
                row ->
                    new CreditViews.Notification(
                        row.getId(),
                        row.getMsgType(),
                        row.getTitle(),
                        row.getContent(),
                        row.getBizId(),
                        row.isReadFlag(),
                        CreditViews.time(row.getCreateTime())))
            .toList();
    return new CreditViews.NotificationPage(total, unread, list);
  }

  /** Marks one of the caller's own messages read. Another user's id answers 40400. */
  @Transactional
  public boolean read(long userId, long messageId) {
    UserMessage row =
        messages.findByIdAndUserIdAndDeletedFalse(messageId, userId).orElseThrow(ApiException::notFound);
    if (!row.isReadFlag()) {
      row.setReadFlag(true);
      messages.save(row);
    }
    return true;
  }

  /** Stores the mini program template ids the user accepted. Replays are deduplicated by idempotency. */
  @Transactional
  public boolean subscribe(long userId, List<String> templateIds) {
    List<String> cleaned = new ArrayList<>();
    if (templateIds != null) {
      if (templateIds.size() > MAX_TEMPLATES) {
        throw ApiException.bad("templateIds", "一次最多订阅 " + MAX_TEMPLATES + " 个模板");
      }
      for (String raw : templateIds) {
        if (raw == null || raw.trim().isEmpty()) {
          throw ApiException.bad("templateIds", "templateIds 不能包含空值");
        }
        String value = raw.trim();
        if (value.codePointCount(0, value.length()) > TEMPLATE_MAX) {
          throw ApiException.bad("templateIds", "模板 id 过长");
        }
        cleaned.add(value);
      }
    }
    String joined = String.join(",", cleaned);
    if (joined.length() > TEMPLATE_IDS_MAX) {
      throw ApiException.bad("templateIds", "templateIds 过多");
    }
    SubscribeLog row = new SubscribeLog();
    row.setUserId(userId);
    row.setTemplateIds(joined);
    subscriptions.save(row);
    return true;
  }
}
