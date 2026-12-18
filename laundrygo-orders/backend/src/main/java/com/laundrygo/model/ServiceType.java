package com.laundrygo.model;

import jakarta.persistence.*;

@Entity
@Table(name = "service_types")
public class ServiceType {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20, unique = true)
  private ServiceCode code;

  @Column(nullable = false, length = 100)
  private String name;

  @Column(name = "price_per_kg", nullable = false)
  private int pricePerKg;

  @Column(name = "daily_capacity_kg", nullable = false)
  private int dailyCapacityKg;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public ServiceCode getCode() { return code; }
  public void setCode(ServiceCode code) { this.code = code; }

  public String getName() { return name; }
  public void setName(String name) { this.name = name; }

  public int getPricePerKg() { return pricePerKg; }
  public void setPricePerKg(int pricePerKg) { this.pricePerKg = pricePerKg; }

  public int getDailyCapacityKg() { return dailyCapacityKg; }
  public void setDailyCapacityKg(int dailyCapacityKg) { this.dailyCapacityKg = dailyCapacityKg; }
}
