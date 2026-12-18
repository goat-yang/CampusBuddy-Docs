package com.shu.campusbuddy.credit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Credit numbers from application.yml. GET /credit/rule, the ledger listeners and the admin
 * endpoints all read these values here, so the rule is never hard-coded twice.
 */
@ConfigurationProperties(prefix = "campusbuddy.credit")
public class CreditProperties {

  private int init = 100;
  private int completeDelta = 2;
  private int lateCancelDelta = -5;
  private int noshowDelta = -10;
  private int banPublishBelow = 60;
  private int banEnrollBelow = 40;

  public int getInit() {
    return init;
  }

  public void setInit(int init) {
    this.init = init;
  }

  public int getCompleteDelta() {
    return completeDelta;
  }

  public void setCompleteDelta(int completeDelta) {
    this.completeDelta = completeDelta;
  }

  public int getLateCancelDelta() {
    return lateCancelDelta;
  }

  public void setLateCancelDelta(int lateCancelDelta) {
    this.lateCancelDelta = lateCancelDelta;
  }

  public int getNoshowDelta() {
    return noshowDelta;
  }

  public void setNoshowDelta(int noshowDelta) {
    this.noshowDelta = noshowDelta;
  }

  public int getBanPublishBelow() {
    return banPublishBelow;
  }

  public void setBanPublishBelow(int banPublishBelow) {
    this.banPublishBelow = banPublishBelow;
  }

  public int getBanEnrollBelow() {
    return banEnrollBelow;
  }

  public void setBanEnrollBelow(int banEnrollBelow) {
    this.banEnrollBelow = banEnrollBelow;
  }
}
