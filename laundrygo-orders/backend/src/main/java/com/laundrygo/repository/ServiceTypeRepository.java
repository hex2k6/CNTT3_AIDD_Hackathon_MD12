package com.laundrygo.repository;

import com.laundrygo.model.ServiceCode;
import com.laundrygo.model.ServiceType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServiceTypeRepository extends JpaRepository<ServiceType, Long> {
  List<ServiceType> findAllByOrderByIdAsc();

  Optional<ServiceType> findByCode(ServiceCode code);
}
