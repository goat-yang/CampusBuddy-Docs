package com.shu.campusbuddy.reco;

import com.shu.campusbuddy.common.BeijingTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** The single configured ranking profile. Row id is always 1. */
@Entity
@Table(name = "t_reco_config")
public class RecoConfigRow {

  @Id
  private Long id;

  @Column(name = "w_tag", nullable = false)
  private BigDecimal tagWeight;

  @Column(name = "w_time", nullable = false)
  private BigDecimal timeWeight;

  @Column(name = "w_geo", nullable = false)
  private BigDecimal geoWeight;

  @Column(name = "w_credit", nullable = false)
  private BigDecimal creditWeight;

  @Column(name = "w_hot", nullable = false)
  private BigDecimal hotWeight;

  @Column(name = "w_cf", nullable = false)
  private BigDecimal cfWeight;

  @Column(name = "recall_size", nullable = false)
  private int recallSize;

  @Column(name = "cache_ttl_sec", nullable = false)
  private int cacheTtlSec;

  @Column(name = "operator_id")
  private Long operatorId;

  @Column(name = "update_time", nullable = false)
  private LocalDateTime updateTime;

  public void touch(Long operator) {
    this.operatorId = operator;
    this.updateTime = LocalDateTime.now(BeijingTime.ZONE);
  }

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public BigDecimal getTagWeight() {
    return tagWeight;
  }

  public void setTagWeight(BigDecimal tagWeight) {
    this.tagWeight = tagWeight;
  }

  public BigDecimal getTimeWeight() {
    return timeWeight;
  }

  public void setTimeWeight(BigDecimal timeWeight) {
    this.timeWeight = timeWeight;
  }

  public BigDecimal getGeoWeight() {
    return geoWeight;
  }

  public void setGeoWeight(BigDecimal geoWeight) {
    this.geoWeight = geoWeight;
  }

  public BigDecimal getCreditWeight() {
    return creditWeight;
  }

  public void setCreditWeight(BigDecimal creditWeight) {
    this.creditWeight = creditWeight;
  }

  public BigDecimal getHotWeight() {
    return hotWeight;
  }

  public void setHotWeight(BigDecimal hotWeight) {
    this.hotWeight = hotWeight;
  }

  public BigDecimal getCfWeight() {
    return cfWeight;
  }

  public void setCfWeight(BigDecimal cfWeight) {
    this.cfWeight = cfWeight;
  }

  public int getRecallSize() {
    return recallSize;
  }

  public void setRecallSize(int recallSize) {
    this.recallSize = recallSize;
  }

  public int getCacheTtlSec() {
    return cacheTtlSec;
  }

  public void setCacheTtlSec(int cacheTtlSec) {
    this.cacheTtlSec = cacheTtlSec;
  }

  public Long getOperatorId() {
    return operatorId;
  }

  public LocalDateTime getUpdateTime() {
    return updateTime;
  }
}
