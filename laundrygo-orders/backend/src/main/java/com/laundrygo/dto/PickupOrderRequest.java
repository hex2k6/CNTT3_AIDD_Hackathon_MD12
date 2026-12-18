package com.laundrygo.dto;

public class PickupOrderRequest {
  private String paymentMethod;
  private Integer lostWeightKg;

  public String getPaymentMethod() { return paymentMethod; }
  public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

  public Integer getLostWeightKg() { return lostWeightKg; }
  public void setLostWeightKg(Integer lostWeightKg) { this.lostWeightKg = lostWeightKg; }
}
