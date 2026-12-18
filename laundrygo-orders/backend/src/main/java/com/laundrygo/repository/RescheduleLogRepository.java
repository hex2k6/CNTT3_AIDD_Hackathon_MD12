package com.laundrygo.repository;

import com.laundrygo.model.RescheduleLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RescheduleLogRepository extends JpaRepository<RescheduleLog, Long> {
  List<RescheduleLog> findByOrderIdOrderByIdAsc(Long orderId);
}
