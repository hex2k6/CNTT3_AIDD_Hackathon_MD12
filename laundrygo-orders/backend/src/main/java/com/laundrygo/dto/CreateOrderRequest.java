package com.laundrygo.dto;

public class CreateOrderRequest {
  private Long customerId;
  private String serviceType;
  private Integer weightKg;
  private String washDate;

  public Long getCustomerId() { return customerId; }
  public void setCustomerId(Long customerId) { this.customerId = customerId; }

  public String getServiceType() { return serviceType; }
  public void setServiceType(String serviceType) { this.serviceType = serviceType; }

  public Integer getWeightKg() { return weightKg; }
  public void setWeightKg(Integer weightKg) { this.weightKg = weightKg; }

  public String getWashDate() { return washDate; }
  public void setWashDate(String washDate) { this.washDate = washDate; }
}
