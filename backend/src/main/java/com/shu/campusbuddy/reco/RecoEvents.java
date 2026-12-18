package com.shu.campusbuddy.reco;

import java.util.List;

/** Facts module C publishes. Module D turns an invite into a站内信; C does not send messages. */
public final class RecoEvents {

  private RecoEvents() {}

  public record Invited(long activityId, long fromUserId, List<Long> userIds) {}
}
