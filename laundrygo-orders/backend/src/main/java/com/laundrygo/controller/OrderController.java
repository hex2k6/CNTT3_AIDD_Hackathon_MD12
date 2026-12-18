package com.laundrygo.controller;

import com.laundrygo.dto.CreateOrderRequest;
import com.laundrygo.model.LaundryOrder;
import com.laundrygo.service.OrderService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
  private final OrderService orderService;

  public OrderController(OrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping
  public Map<String, List<LaundryOrder>> listOrders(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String serviceType,
      @RequestParam(required = false) String washDate) {
    return Map.of("orders", orderService.listOrders(status, serviceType, washDate));
  }

  @PostMapping
  public ResponseEntity<Map<String, LaundryOrder>> createOrder(@RequestBody CreateOrderRequest request) {
    LaundryOrder created = orderService.createOrder(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("order", created));
  }

  @PostMapping("/{id}/ready")
  public Map<String, LaundryOrder> markReady(@PathVariable Long id) {
    return Map.of("order", orderService.markReady(id));
  }
}
