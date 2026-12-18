package com.shu.campusbuddy.credit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Passes one activity in its own transaction. A batch calls this once per id, so a row that cannot
 * be audited rolls back only itself and does not mark the batch transaction rollback-only.
 */
@Service
public class IsolatedAudit {

  private final AdminService admin;

  public IsolatedAudit(AdminService admin) {
    this.admin = admin;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void pass(long adminId, long activityId, String ip) {
    admin.audit(adminId, activityId, "PASS", null, ip);
  }
}
