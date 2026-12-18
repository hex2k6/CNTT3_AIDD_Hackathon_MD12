package com.laundrygo.repository;

import com.laundrygo.model.LaundryOrder;
import com.laundrygo.model.OrderStatus;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LaundryOrderRepository extends JpaRepository<LaundryOrder, Long> {
  List<LaundryOrder> findAllByOrderByIdAsc();

  List<LaundryOrder> findByServiceTypeIdAndWashDateAndStatusNot(Long serviceTypeId, LocalDate washDate, OrderStatus status);
}
