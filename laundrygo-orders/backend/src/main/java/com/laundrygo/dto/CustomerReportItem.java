package com.laundrygo.dto;

public class CustomerReportItem {
  private final Long customerId;
  private final String customerName;
  private final int pickedUpOrderCount;
  private final int lateOrderCount;
  private final int totalAmount;

  public CustomerReportItem(
      Long customerId, String customerName, int pickedUpOrderCount, int lateOrderCount, int totalAmount) {
    this.customerId = customerId;
    this.customerName = customerName;
    this.pickedUpOrderCount = pickedUpOrderCount;
    this.lateOrderCount = lateOrderCount;
    this.totalAmount = totalAmount;
  }

  public Long getCustomerId() { return customerId; }
  public String getCustomerName() { return customerName; }
  public int getPickedUpOrderCount() { return pickedUpOrderCount; }
  public int getLateOrderCount() { return lateOrderCount; }
  public int getTotalAmount() { return totalAmount; }
}
