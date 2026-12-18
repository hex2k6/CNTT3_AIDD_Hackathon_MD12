package com.laundrygo.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "reschedule_logs")
public class RescheduleLog {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "order_id", nullable = false)
  private Long orderId;

  @Column(name = "old_wash_date", nullable = false)
  private LocalDate oldWashDate;

  @Column(name = "new_wash_date", nullable = false)
  private LocalDate newWashDate;

  @Column(name = "moved_days", nullable = false)
  private int movedDays;

  @Column(nullable = false)
  private int fee;

  @Column(name = "rescheduled_date", nullable = false)
  private LocalDate rescheduledDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Long getOrderId() { return orderId; }
  public void setOrderId(Long orderId) { this.orderId = orderId; }

  public LocalDate getOldWashDate() { return oldWashDate; }
  public void setOldWashDate(LocalDate oldWashDate) { this.oldWashDate = oldWashDate; }

  public LocalDate getNewWashDate() { return newWashDate; }
  public void setNewWashDate(LocalDate newWashDate) { this.newWashDate = newWashDate; }

  public int getMovedDays() { return movedDays; }
  public void setMovedDays(int movedDays) { this.movedDays = movedDays; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getRescheduledDate() { return rescheduledDate; }
  public void setRescheduledDate(LocalDate rescheduledDate) { this.rescheduledDate = rescheduledDate; }
}
