package com.laundrygo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.laundrygo.controller.OrderController;
import com.laundrygo.exception.GlobalExceptionHandler;
import com.laundrygo.model.Customer;
import com.laundrygo.model.LaundryOrder;
import com.laundrygo.model.OrderStatus;
import com.laundrygo.model.ServiceCode;
import com.laundrygo.model.ServiceType;
import com.laundrygo.repository.CustomerRepository;
import com.laundrygo.repository.LaundryOrderRepository;
import com.laundrygo.repository.RescheduleLogRepository;
import com.laundrygo.repository.ServiceTypeRepository;
import com.laundrygo.service.OrderService;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class OrderFeature41Test {

  @Mock private LaundryOrderRepository orderRepository;
  @Mock private CustomerRepository customerRepository;
  @Mock private ServiceTypeRepository serviceTypeRepository;
  @Mock private RescheduleLogRepository rescheduleLogRepository;

  private OrderService orderService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    orderService = new OrderService(
        orderRepository, customerRepository, serviceTypeRepository, rescheduleLogRepository, "2026-12-22");
    OrderController controller = new OrderController(orderService);
    mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .setMessageConverters(new MappingJackson2HttpMessageConverter(
            Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build()))
        .build();
  }

  private LaundryOrder sampleOrder(Long id, ServiceCode code, LocalDate washDate, OrderStatus status) {
    Customer customer = new Customer();
    customer.setId(1L);
    customer.setName("Nguyen Thi Lan");
    customer.setPoints(40);

    ServiceType service = new ServiceType();
    service.setId(1L);
    service.setCode(code);
    service.setName(code.name());
    service.setPricePerKg(20000);
    service.setDailyCapacityKg(30);

    LaundryOrder order = new LaundryOrder();
    order.setId(id);
    order.setCustomer(customer);
    order.setServiceType(service);
    order.setWeightKg(5);
    order.setWashDate(washDate);
    order.setWashFee(100000);
    order.setStatus(status);
    return order;
  }

  @Test
  void listOrders_combinesStatusServiceTypeAndWashDate() throws Exception {
    LaundryOrder o1 = sampleOrder(1L, ServiceCode.WASH_FOLD, LocalDate.of(2026, 12, 27), OrderStatus.RECEIVED);
    LaundryOrder o2 = sampleOrder(2L, ServiceCode.DRY_CLEAN, LocalDate.of(2026, 12, 27), OrderStatus.RECEIVED);
    LaundryOrder o3 = sampleOrder(3L, ServiceCode.WASH_FOLD, LocalDate.of(2026, 12, 27), OrderStatus.READY);
    LaundryOrder o4 = sampleOrder(4L, ServiceCode.WASH_FOLD, LocalDate.of(2026, 12, 28), OrderStatus.RECEIVED);
    when(orderRepository.findAllByOrderByIdAsc()).thenReturn(List.of(o1, o2, o3, o4));

    mockMvc.perform(get("/api/orders")
            .param("status", "RECEIVED")
            .param("serviceType", "WASH_FOLD")
            .param("washDate", "2026-12-27"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders.length()").value(1))
        .andExpect(jsonPath("$.orders[0].id").value(1));
  }

  @Test
  void listOrders_rejectsInvalidStatusServiceTypeAndImpossibleDatesWith400() throws Exception {
    mockMvc.perform(get("/api/orders").param("status", "DONE"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(get("/api/orders").param("serviceType", "IRON"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(get("/api/orders").param("washDate", "2026-13-01"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(get("/api/orders").param("washDate", "2026-02-29"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void markReady_marksReceivedOrderOnOrBeforeTodayAndSetsPickupDeadlineTodayPlus2() throws Exception {
    LaundryOrder pastOrder = sampleOrder(3L, ServiceCode.WASH_FOLD, LocalDate.of(2026, 12, 21), OrderStatus.RECEIVED);
    LaundryOrder todayOrder = sampleOrder(1L, ServiceCode.WASH_FOLD, LocalDate.of(2026, 12, 22), OrderStatus.RECEIVED);
    when(orderRepository.findById(3L)).thenReturn(Optional.of(pastOrder));
    when(orderRepository.findById(1L)).thenReturn(Optional.of(todayOrder));
    when(orderRepository.save(any(LaundryOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    mockMvc.perform(post("/api/orders/3/ready"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.status").value("READY"))
        .andExpect(jsonPath("$.order.pickupDeadline").value("2026-12-24"));

    LaundryOrder updatedToday = orderService.markReady(1L);
    assertThat(updatedToday.getStatus()).isEqualTo(OrderStatus.READY);
    assertThat(updatedToday.getPickupDeadline()).isEqualTo(LocalDate.of(2026, 12, 24));
  }

  @Test
  void markReady_rejectsFutureWashDateWrongStatusNonExistentAndNonNumericId() throws Exception {
    LaundryOrder futureOrder = sampleOrder(2L, ServiceCode.DRY_CLEAN, LocalDate.of(2026, 12, 24), OrderStatus.RECEIVED);
    LaundryOrder readyOrder = sampleOrder(12L, ServiceCode.WASH_FOLD, LocalDate.of(2026, 12, 20), OrderStatus.READY);
    when(orderRepository.findById(2L)).thenReturn(Optional.of(futureOrder));
    when(orderRepository.findById(12L)).thenReturn(Optional.of(readyOrder));
    when(orderRepository.findById(999L)).thenReturn(Optional.empty());

    mockMvc.perform(post("/api/orders/2/ready"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/orders/12/ready"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/orders/999/ready"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mockMvc.perform(post("/api/orders/abc/ready"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }
}
