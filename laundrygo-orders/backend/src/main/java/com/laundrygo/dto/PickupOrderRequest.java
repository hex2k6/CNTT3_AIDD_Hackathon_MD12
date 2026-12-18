package com.laundrygo.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

public class PickupOrderRequest {
  private String paymentMethod;

  @JsonDeserialize(using = StrictIntegerDeserializer.class)
  private Integer lostWeightKg;

  public String getPaymentMethod() { return paymentMethod; }
  public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

  public Integer getLostWeightKg() { return lostWeightKg; }
  public void setLostWeightKg(Integer lostWeightKg) { this.lostWeightKg = lostWeightKg; }
}
