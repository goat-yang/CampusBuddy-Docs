package com.shu.campusbuddy.activity;

import com.shu.campusbuddy.auth.AuthContext;
import com.shu.campusbuddy.auth.CurrentUser;
import com.shu.campusbuddy.common.ApiException;

import static com.shu.campusbuddy.activity.ActivityModel.*;

final class ActivityAccess {
  private ActivityAccess() {}

  static CurrentUser current() {
    return AuthContext.require();
  }

  static void bound(CurrentUser user) {
    if (!user.campusBound()) {
      throw ApiException.forbidden("请先绑定学号", null);
    }
  }

  static boolean admin(CurrentUser user) {
    return "ADMIN".equals(user.role());
  }

  static void owner(Activity activity, CurrentUser user) {
    if (activity.publisherId() != user.id()) {
      throw ApiException.notFound();
    }
  }

  static void manager(Activity activity, CurrentUser user) {
    if (activity.publisherId() != user.id() && !admin(user)) {
      throw ApiException.forbidden("仅活动发起人或管理员可管理名单", null);
    }
  }

  static boolean allowed(Account account, boolean publish) {
    String status = account.accountStatus();
    return account.campusBound() && !"BANNED_ALL".equals(status)
        && !(publish ? "BANNED_PUBLISH".equals(status) : "BANNED_ENROLL".equals(status));
  }

  static ApiException state(String message) {
    return ApiException.conflict(40901, message, "status");
  }
}
