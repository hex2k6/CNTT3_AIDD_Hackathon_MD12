package com.laundrygo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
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
import com.laundrygo.model.RescheduleLog;
import com.laundrygo.model.ServiceCode;
import com.laundrygo.model.ServiceType;
import com.laundrygo.repository.CustomerRepository;
import com.laundrygo.repository.LaundryOrderRepository;
import com.laundrygo.repository.RescheduleLogRepository;
import com.laundrygo.repository.ServiceTypeRepository;
import com.laundrygo.service.OrderService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class OrderFeature42Test {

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

  private ServiceType serviceType(Long id, ServiceCode code, int price, int capacity) {
    ServiceType st = new ServiceType();
    st.setId(id);
    st.setCode(code);
    st.setName(code.name());
    st.setPricePerKg(price);
    st.setDailyCapacityKg(capacity);
    return st;
  }

  private LaundryOrder sampleOrder(
      Long id, ServiceType st, int weightKg, LocalDate washDate, OrderStatus status, int rescheduleCount, int rescheduleFee) {
    Customer customer = new Customer();
    customer.setId(1L);
    customer.setName("Nguyen Thi Lan");
    customer.setPoints(40);

    LaundryOrder order = new LaundryOrder();
    order.setId(id);
    order.setCustomer(customer);
    order.setServiceType(st);
    order.setWeightKg(weightKg);
    order.setWashDate(washDate);
    order.setWashFee(weightKg * st.getPricePerKg());
    order.setStatus(status);
    order.setRescheduleCount(rescheduleCount);
    order.setRescheduleFee(rescheduleFee);
    return order;
  }

  @Test
  void rescheduleOrder_calculatesExactFeesFor1And3And5DaysAndAccumulatesFee() throws Exception {
    ServiceType washFold = serviceType(1L, ServiceCode.WASH_FOLD, 20000, 30);
    assertThat(orderService.calculateHoldingFee(1)).isEqualTo(6000);
    assertThat(orderService.calculateHoldingFee(3)).isEqualTo(24000);
    assertThat(orderService.calculateHoldingFee(5)).isEqualTo(42000);

    LaundryOrder order16 = sampleOrder(16L, washFold, 8, LocalDate.of(2026, 12, 23), OrderStatus.RECEIVED, 1, 6000);
    List<RescheduleLog> savedLogs = new ArrayList<>();
    when(orderRepository.findById(16L)).thenReturn(Optional.of(order16));
    when(orderRepository.findByServiceTypeIdAndWashDateAndStatusNot(1L, LocalDate.of(2026, 12, 25), OrderStatus.CANCELLED))
        .thenReturn(List.of());
    when(orderRepository.save(any(LaundryOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.save(any(RescheduleLog.class))).thenAnswer(inv -> {
      RescheduleLog log = inv.getArgument(0);
      log.setId(1L);
      savedLogs.add(log);
      return log;
    });
    when(rescheduleLogRepository.findByOrderIdOrderByIdAsc(16L)).thenAnswer(inv -> savedLogs);

    mockMvc.perform(post("/api/orders/16/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newWashDate\":\"2026-12-25\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(15000))
        .andExpect(jsonPath("$.order.washDate").value("2026-12-25"))
        .andExpect(jsonPath("$.order.rescheduleCount").value(2))
        .andExpect(jsonPath("$.order.rescheduleFee").value(21000))
        .andExpect(jsonPath("$.history.length()").value(1))
        .andExpect(jsonPath("$.history[0].oldWashDate").value("2026-12-23"))
        .andExpect(jsonPath("$.history[0].newWashDate").value("2026-12-25"))
        .andExpect(jsonPath("$.history[0].movedDays").value(2))
        .andExpect(jsonPath("$.history[0].fee").value(15000))
        .andExpect(jsonPath("$.history[0].rescheduledDate").value("2026-12-22"));

    ArgumentCaptor<RescheduleLog> captor = ArgumentCaptor.forClass(RescheduleLog.class);
    verify(rescheduleLogRepository).save(captor.capture());
    assertThat(captor.getValue().getRescheduledDate()).isEqualTo(LocalDate.of(2026, 12, 22));
  }

  @Test
  void rescheduleOrder_allowsExactCapacityMatchAndRejectsExceededCapacityKeepingOldDate() throws Exception {
    ServiceType washFold = serviceType(1L, ServiceCode.WASH_FOLD, 20000, 30);
    LaundryOrder existing8 = sampleOrder(8L, washFold, 12, LocalDate.of(2026, 12, 27), OrderStatus.RECEIVED, 0, 0);
    LaundryOrder existing9 = sampleOrder(9L, washFold, 15, LocalDate.of(2026, 12, 27), OrderStatus.RECEIVED, 0, 0);

    LaundryOrder order5TooHeavy = sampleOrder(5L, washFold, 4, LocalDate.of(2026, 12, 25), OrderStatus.RECEIVED, 0, 0);
    when(orderRepository.findById(5L)).thenReturn(Optional.of(order5TooHeavy));
    when(orderRepository.findByServiceTypeIdAndWashDateAndStatusNot(1L, LocalDate.of(2026, 12, 27), OrderStatus.CANCELLED))
        .thenReturn(List.of(existing8, existing9));

    mockMvc.perform(post("/api/orders/5/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newWashDate\":\"2026-12-27\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());
    assertThat(order5TooHeavy.getWashDate()).isEqualTo(LocalDate.of(2026, 12, 25));

    LaundryOrder orderExactFit = sampleOrder(30L, washFold, 3, LocalDate.of(2026, 12, 25), OrderStatus.RECEIVED, 0, 0);
    when(orderRepository.findById(30L)).thenReturn(Optional.of(orderExactFit));
    when(orderRepository.save(any(LaundryOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(rescheduleLogRepository.findByOrderIdOrderByIdAsc(30L)).thenReturn(List.of());

    mockMvc.perform(post("/api/orders/30/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newWashDate\":\"2026-12-27\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(15000))
        .andExpect(jsonPath("$.order.washDate").value("2026-12-27"));
  }

  @Test
  void rescheduleOrder_enforcesValidationPrecedence404Then409StatusThen400DateThen409TodayThen400RangeThen409Limit() throws Exception {
    ServiceType dryClean = serviceType(2L, ServiceCode.DRY_CLEAN, 45000, 12);
    LaundryOrder readyOldOrder = sampleOrder(14L, dryClean, 6, LocalDate.of(2026, 12, 16), OrderStatus.READY, 0, 0);
    LaundryOrder cancelledFutureOrder = sampleOrder(10L, dryClean, 5, LocalDate.of(2026, 12, 25), OrderStatus.CANCELLED, 0, 0);
    LaundryOrder todayOrder = sampleOrder(1L, dryClean, 5, LocalDate.of(2026, 12, 22), OrderStatus.RECEIVED, 0, 0);
    LaundryOrder futureOrder = sampleOrder(2L, dryClean, 3, LocalDate.of(2026, 12, 24), OrderStatus.RECEIVED, 0, 0);
    LaundryOrder limitReachedOrder = sampleOrder(6L, dryClean, 2, LocalDate.of(2026, 12, 27), OrderStatus.RECEIVED, 2, 12000);

    when(orderRepository.findById(999L)).thenReturn(Optional.empty());
    when(orderRepository.findById(14L)).thenReturn(Optional.of(readyOldOrder));
    when(orderRepository.findById(10L)).thenReturn(Optional.of(cancelledFutureOrder));
    when(orderRepository.findById(1L)).thenReturn(Optional.of(todayOrder));
    when(orderRepository.findById(2L)).thenReturn(Optional.of(futureOrder));
    when(orderRepository.findById(6L)).thenReturn(Optional.of(limitReachedOrder));

    // 404 first even with empty payload
    mockMvc.perform(post("/api/orders/999/reschedule").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isNotFound());

    // 409 on READY order even when target date is 9 days (> 5) after old washDate
    mockMvc.perform(post("/api/orders/14/reschedule").contentType(MediaType.APPLICATION_JSON).content("{\"newWashDate\":\"2026-12-25\"}"))
        .andExpect(status().isConflict());

    // 409 on CANCELLED order #10
    mockMvc.perform(post("/api/orders/10/reschedule").contentType(MediaType.APPLICATION_JSON).content("{\"newWashDate\":\"2026-12-26\"}"))
        .andExpect(status().isConflict());

    // 400 on malformed/impossible calendar date
    mockMvc.perform(post("/api/orders/2/reschedule").contentType(MediaType.APPLICATION_JSON).content("{\"newWashDate\":\"2026-13-01\"}"))
        .andExpect(status().isBadRequest());

    // 409 when washDate == TODAY
    mockMvc.perform(post("/api/orders/1/reschedule").contentType(MediaType.APPLICATION_JSON).content("{\"newWashDate\":\"2026-12-24\"}"))
        .andExpect(status().isConflict());

    // 400 when newWashDate <= washDate or movedDays > 5
    mockMvc.perform(post("/api/orders/2/reschedule").contentType(MediaType.APPLICATION_JSON).content("{\"newWashDate\":\"2026-12-24\"}"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/orders/2/reschedule").contentType(MediaType.APPLICATION_JSON).content("{\"newWashDate\":\"2026-12-30\"}"))
        .andExpect(status().isBadRequest());

    // 409 on 3rd reschedule (rescheduleCount == 2)
    mockMvc.perform(post("/api/orders/6/reschedule").contentType(MediaType.APPLICATION_JSON).content("{\"newWashDate\":\"2026-12-28\"}"))
        .andExpect(status().isConflict());
  }

  @Test
  void rescheduleOrder_worksWithCustomDynamicTodayAndCapacityAndGetOrderDetailReturnsHistory() throws Exception {
    OrderService customService = new OrderService(
        orderRepository, customerRepository, serviceTypeRepository, rescheduleLogRepository, "2027-05-10");
    ServiceType customType = serviceType(9L, ServiceCode.BEDDING, 55000, 15);
    LaundryOrder customOrder = sampleOrder(50L, customType, 10, LocalDate.of(2027, 5, 12), OrderStatus.RECEIVED, 0, 0);

    when(orderRepository.findById(50L)).thenReturn(Optional.of(customOrder));
    when(orderRepository.findByServiceTypeIdAndWashDateAndStatusNot(9L, LocalDate.of(2027, 5, 15), OrderStatus.CANCELLED))
        .thenReturn(List.of());
    when(orderRepository.save(any(LaundryOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    RescheduleLog persistedLog = new RescheduleLog();
    persistedLog.setId(7L);
    persistedLog.setOrderId(50L);
    persistedLog.setOldWashDate(LocalDate.of(2027, 5, 12));
    persistedLog.setNewWashDate(LocalDate.of(2027, 5, 15));
    persistedLog.setMovedDays(3);
    persistedLog.setFee(24000);
    persistedLog.setRescheduledDate(LocalDate.of(2027, 5, 10));
    when(rescheduleLogRepository.findByOrderIdOrderByIdAsc(50L)).thenReturn(List.of(persistedLog));

    Map<String, Object> result = customService.rescheduleOrder(50L, "2027-05-15");
    assertThat(result.get("fee")).isEqualTo(24000);

    // Custom dailyCapacityKg=15 rejects 6 + 10 = 16 > 15 with 409 (proving 30 from init.sql is not hardcoded)
    LaundryOrder existing6Kg = sampleOrder(51L, customType, 6, LocalDate.of(2027, 5, 16), OrderStatus.RECEIVED, 0, 0);
    LaundryOrder another10Kg = sampleOrder(52L, customType, 10, LocalDate.of(2027, 5, 12), OrderStatus.RECEIVED, 0, 0);
    when(orderRepository.findById(52L)).thenReturn(Optional.of(another10Kg));
    when(orderRepository.findByServiceTypeIdAndWashDateAndStatusNot(9L, LocalDate.of(2027, 5, 16), OrderStatus.CANCELLED))
        .thenReturn(List.of(existing6Kg));
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> customService.rescheduleOrder(52L, "2027-05-16"))
        .isInstanceOf(com.laundrygo.exception.ApiException.class)
        .extracting("status")
        .isEqualTo(org.springframework.http.HttpStatus.CONFLICT);

    mockMvc.perform(get("/api/orders/50"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.id").value(50))
        .andExpect(jsonPath("$.history[0].rescheduledDate").value("2027-05-10"));

    mockMvc.perform(get("/api/orders/abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }
}
