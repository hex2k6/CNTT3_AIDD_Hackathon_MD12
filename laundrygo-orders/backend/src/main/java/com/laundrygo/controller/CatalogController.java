package com.laundrygo.controller;

import com.laundrygo.model.Customer;
import com.laundrygo.model.ServiceType;
import com.laundrygo.service.OrderService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class CatalogController {
  private final OrderService orderService;

  public CatalogController(OrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping("/service-types")
  public Map<String, List<ServiceType>> listServiceTypes() {
    return Map.of("serviceTypes", orderService.listServiceTypes());
  }

  @GetMapping("/customers")
  public Map<String, List<Customer>> listCustomers() {
    return Map.of("customers", orderService.listCustomers());
  }
}
