package com.laundrygo.repository;

import com.laundrygo.model.Customer;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
  List<Customer> findAllByOrderByIdAsc();
}
