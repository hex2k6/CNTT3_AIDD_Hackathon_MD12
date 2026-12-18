package com.laundrygo.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "laundry_orders")
public class LaundryOrder {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "customer_id", nullable = false)
  private Customer customer;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "service_type_id", nullable = false)
  private ServiceType serviceType;

  @Column(name = "weight_kg", nullable = false)
  private int weightKg;

  @Column(name = "wash_date", nullable = false)
  private LocalDate washDate;

  @Column(name = "wash_fee", nullable = false)
  private int washFee;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private OrderStatus status = OrderStatus.RECEIVED;

  @Column(name = "reschedule_count", nullable = false)
  private int rescheduleCount = 0;

  @Column(name = "reschedule_fee", nullable = false)
  private int rescheduleFee = 0;

  @Column(name = "pickup_deadline")
  private LocalDate pickupDeadline;

  @Column(name = "storage_fee", nullable = false)
  private int storageFee = 0;

  @Column(name = "points_earned", nullable = false)
  private int pointsEarned = 0;

  @Column(name = "picked_up_date")
  private LocalDate pickedUpDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "payment_method", length = 20, nullable = true)
  private PaymentMethod paymentMethod;

  @Column(name = "lost_weight_kg", nullable = true)
  private Integer lostWeightKg;

  @Column(name = "compensation_amount", nullable = true)
  private Integer compensationAmount;


  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Customer getCustomer() { return customer; }
  public void setCustomer(Customer customer) { this.customer = customer; }

  public ServiceType getServiceType() { return serviceType; }
  public void setServiceType(ServiceType serviceType) { this.serviceType = serviceType; }

  public int getWeightKg() { return weightKg; }
  public void setWeightKg(int weightKg) { this.weightKg = weightKg; }

  public LocalDate getWashDate() { return washDate; }
  public void setWashDate(LocalDate washDate) { this.washDate = washDate; }

  public int getWashFee() { return washFee; }
  public void setWashFee(int washFee) { this.washFee = washFee; }

  public OrderStatus getStatus() { return status; }
  public void setStatus(OrderStatus status) { this.status = status; }

  public int getRescheduleCount() { return rescheduleCount; }
  public void setRescheduleCount(int rescheduleCount) { this.rescheduleCount = rescheduleCount; }

  public int getRescheduleFee() { return rescheduleFee; }
  public void setRescheduleFee(int rescheduleFee) { this.rescheduleFee = rescheduleFee; }

  public LocalDate getPickupDeadline() { return pickupDeadline; }
  public void setPickupDeadline(LocalDate pickupDeadline) { this.pickupDeadline = pickupDeadline; }

  public int getStorageFee() { return storageFee; }
  public void setStorageFee(int storageFee) { this.storageFee = storageFee; }

  public int getPointsEarned() { return pointsEarned; }
  public void setPointsEarned(int pointsEarned) { this.pointsEarned = pointsEarned; }

  public LocalDate getPickedUpDate() { return pickedUpDate; }
  public void setPickedUpDate(LocalDate pickedUpDate) { this.pickedUpDate = pickedUpDate; }

  public PaymentMethod getPaymentMethod() { return paymentMethod; }
  public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }

  public Integer getLostWeightKg() { return lostWeightKg; }
  public void setLostWeightKg(Integer lostWeightKg) { this.lostWeightKg = lostWeightKg; }

  public Integer getCompensationAmount() { return compensationAmount; }
  public void setCompensationAmount(Integer compensationAmount) { this.compensationAmount = compensationAmount; }
}
