package com.laundrygo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.SerializationFeature;
import com.laundrygo.controller.OrderController;
import com.laundrygo.controller.ReportController;
import com.laundrygo.exception.GlobalExceptionHandler;
import com.laundrygo.model.Customer;
import com.laundrygo.model.LaundryOrder;
import com.laundrygo.model.OrderStatus;
import com.laundrygo.model.PaymentMethod;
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
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class OrderFeature43Test {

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
    OrderController orderController = new OrderController(orderService);
    ReportController reportController = new ReportController(orderService);
    mockMvc = MockMvcBuilders.standaloneSetup(orderController, reportController)
        .setControllerAdvice(new GlobalExceptionHandler())
        .setMessageConverters(new MappingJackson2HttpMessageConverter(
            Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build()))
        .build();
  }

  private Customer customer(Long id, String name, int points) {
    Customer c = new Customer();
    c.setId(id);
    c.setName(name);
    c.setPoints(points);
    return c;
  }

  private ServiceType service(Long id, ServiceCode code, int pricePerKg) {
    ServiceType st = new ServiceType();
    st.setId(id);
    st.setCode(code);
    st.setName(code.name());
    st.setPricePerKg(pricePerKg);
    st.setDailyCapacityKg(30);
    return st;
  }

  private LaundryOrder readyOrder(
      Long id, Customer customer, ServiceType service, int weightKg, int washFee, LocalDate pickupDeadline) {
    LaundryOrder o = new LaundryOrder();
    o.setId(id);
    o.setCustomer(customer);
    o.setServiceType(service);
    o.setWeightKg(weightKg);
    o.setWashDate(pickupDeadline.minusDays(2));
    o.setWashFee(washFee);
    o.setStatus(OrderStatus.READY);
    o.setPickupDeadline(pickupDeadline);
    return o;
  }

  private LaundryOrder pickedUpOrder(
      Long id,
      Customer customer,
      ServiceType service,
      int washFee,
      int rescheduleFee,
      int storageFee,
      LocalDate pickupDeadline,
      LocalDate pickedUpDate) {
    LaundryOrder o = new LaundryOrder();
    o.setId(id);
    o.setCustomer(customer);
    o.setServiceType(service);
    o.setWeightKg(3);
    o.setWashDate(pickupDeadline.minusDays(2));
    o.setWashFee(washFee);
    o.setRescheduleFee(rescheduleFee);
    o.setStorageFee(storageFee);
    o.setStatus(OrderStatus.PICKED_UP);
    o.setPickupDeadline(pickupDeadline);
    o.setPickedUpDate(pickedUpDate);
    o.setPaymentMethod(PaymentMethod.CASH);
    return o;
  }

  @Test
  void pickupOrder_onOrBeforeDeadlineChargesZeroStorageAndAwardsFloorPointsToCustomer() throws Exception {
    Customer lan = customer(1L, "Nguyen Thi Lan", 40);
    ServiceType dryClean = service(2L, ServiceCode.DRY_CLEAN, 45000);
    LaundryOrder onDeadlineOrder = readyOrder(13L, lan, dryClean, 3, 135000, LocalDate.of(2026, 12, 22));

    when(orderRepository.findById(13L)).thenReturn(Optional.of(onDeadlineOrder));
    when(orderRepository.save(any(LaundryOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

    mockMvc.perform(post("/api/orders/13/pickup")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"paymentMethod\":\"CASH\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.status").value("PICKED_UP"))
        .andExpect(jsonPath("$.order.paymentMethod").value("CASH"))
        .andExpect(jsonPath("$.order.storageFee").value(0))
        .andExpect(jsonPath("$.order.pointsEarned").value(13))
        .andExpect(jsonPath("$.order.pickedUpDate").value("2026-12-22"))
        .andExpect(jsonPath("$.order.customer.points").value(53));

    verify(customerRepository).save(lan);
    assertThat(lan.getPoints()).isEqualTo(53);
  }

  @Test
  void pickupOrder_late1DayAndCappedAtWashFeeAwardsZeroPoints() throws Exception {
    Customer hung = customer(2L, "Tran Van Hung", 12);
    ServiceType washFold = service(1L, ServiceCode.WASH_FOLD, 20000);
    LaundryOrder late1Day = readyOrder(31L, hung, washFold, 3, 60000, LocalDate.of(2026, 12, 21));
    LaundryOrder order15Capped = readyOrder(15L, hung, washFold, 2, 40000, LocalDate.of(2026, 12, 15));

    when(orderRepository.findById(31L)).thenReturn(Optional.of(late1Day));
    when(orderRepository.findById(15L)).thenReturn(Optional.of(order15Capped));
    when(orderRepository.save(any(LaundryOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    mockMvc.perform(post("/api/orders/31/pickup")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"paymentMethod\":\"CARD\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.storageFee").value(6000))
        .andExpect(jsonPath("$.order.pointsEarned").value(0))
        .andExpect(jsonPath("$.order.paymentMethod").value("CARD"));

    mockMvc.perform(post("/api/orders/15/pickup")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"paymentMethod\":\"CASH\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.storageFee").value(40000))
        .andExpect(jsonPath("$.order.pointsEarned").value(0));

    assertThat(hung.getPoints()).isEqualTo(12);
  }

  @Test
  void pickupOrder_partialLossOptionADeductsLostKgWaivesStorageAndGrantsOriginalGoodwillPoints() throws Exception {
    Customer hung = customer(2L, "Tran Van Hung", 12);
    ServiceType bedding = service(3L, ServiceCode.BEDDING, 30000);
    LaundryOrder order14 = readyOrder(14L, hung, bedding, 6, 180000, LocalDate.of(2026, 12, 18));

    when(orderRepository.findById(14L)).thenReturn(Optional.of(order14));
    when(orderRepository.save(any(LaundryOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

    mockMvc.perform(post("/api/orders/14/pickup")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"paymentMethod\":\"CARD\",\"lostWeightKg\":2}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.status").value("PICKED_UP"))
        .andExpect(jsonPath("$.order.paymentMethod").value("CARD"))
        .andExpect(jsonPath("$.order.lostWeightKg").value(2))
        .andExpect(jsonPath("$.order.compensationAmount").value(60000))
        .andExpect(jsonPath("$.order.washFee").value(120000))
        .andExpect(jsonPath("$.order.storageFee").value(0))
        .andExpect(jsonPath("$.order.pointsEarned").value(18))
        .andExpect(jsonPath("$.order.customer.points").value(30));
  }

  @Test
  void pickupOrder_rejectsInvalidInputsStatusesAndPostPickupActions() throws Exception {
    Customer lan = customer(1L, "Nguyen Thi Lan", 40);
    ServiceType washFold = service(1L, ServiceCode.WASH_FOLD, 20000);
    LaundryOrder receivedOrder = readyOrder(1L, lan, washFold, 5, 100000, LocalDate.of(2026, 12, 22));
    receivedOrder.setStatus(OrderStatus.RECEIVED);
    LaundryOrder oneKgReady = readyOrder(40L, lan, washFold, 1, 20000, LocalDate.of(2026, 12, 22));
    LaundryOrder pickedOrder = readyOrder(17L, lan, washFold, 4, 80000, LocalDate.of(2026, 12, 12));
    pickedOrder.setStatus(OrderStatus.PICKED_UP);

    when(orderRepository.findById(999L)).thenReturn(Optional.empty());
    when(orderRepository.findById(1L)).thenReturn(Optional.of(receivedOrder));
    when(orderRepository.findById(40L)).thenReturn(Optional.of(oneKgReady));
    when(orderRepository.findById(17L)).thenReturn(Optional.of(pickedOrder));

    mockMvc.perform(post("/api/orders/999/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CASH\"}"))
        .andExpect(status().isNotFound());

    mockMvc.perform(post("/api/orders/1/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CASH\"}"))
        .andExpect(status().isConflict());

    mockMvc.perform(post("/api/orders/40/pickup").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest());

    mockMvc.perform(post("/api/orders/40/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"TRANSFER\"}"))
        .andExpect(status().isBadRequest());

    // lostWeightKg == weightKg (1 on 1 kg order) and negative lostWeightKg -> 400
    mockMvc.perform(post("/api/orders/40/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CASH\",\"lostWeightKg\":1}"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/orders/40/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CASH\",\"lostWeightKg\":-1}"))
        .andExpect(status().isBadRequest());

    // Fractional float, string integer, and non-numeric lostWeightKg or weightKg -> 400 without mutating DB
    LaundryOrder sixKgReady = readyOrder(41L, lan, washFold, 6, 120000, LocalDate.of(2026, 12, 22));
    lenient().when(orderRepository.findById(41L)).thenReturn(Optional.of(sixKgReady));
    mockMvc.perform(post("/api/orders/41/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CARD\",\"lostWeightKg\":1.5}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
    mockMvc.perform(post("/api/orders/41/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CARD\",\"lostWeightKg\":\"1\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
    mockMvc.perform(post("/api/orders/41/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CARD\",\"lostWeightKg\":\"abc\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
    mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
            .content("{\"customerId\":1,\"serviceType\":\"WASH_FOLD\",\"weightKg\":2.5,\"washDate\":\"2026-12-28\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
    verify(orderRepository, never()).save(any(LaundryOrder.class));
    verify(customerRepository, never()).save(any(Customer.class));
    assertThat(sixKgReady.getStatus()).isEqualTo(OrderStatus.READY);
    assertThat(lan.getPoints()).isEqualTo(40);

    // After PICKED_UP, pickup, markReady and reschedule all return 409
    mockMvc.perform(post("/api/orders/17/pickup").contentType(MediaType.APPLICATION_JSON).content("{\"paymentMethod\":\"CASH\"}"))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/orders/17/ready"))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/orders/17/reschedule").contentType(MediaType.APPLICATION_JSON).content("{\"newWashDate\":\"2026-12-25\"}"))
        .andExpect(status().isConflict());
  }

  @Test
  void pickupOrder_worksWithCustomDynamicTodayAndPricePerKg() {
    OrderService customService = new OrderService(
        orderRepository, customerRepository, serviceTypeRepository, rescheduleLogRepository, "2027-08-15");
    Customer customCustomer = customer(9L, "Custom User", 5);
    ServiceType customServiceType = service(9L, ServiceCode.DRY_CLEAN, 37000);
    LaundryOrder customReady = readyOrder(90L, customCustomer, customServiceType, 4, 148000, LocalDate.of(2027, 8, 12));
    when(orderRepository.findById(90L)).thenReturn(Optional.of(customReady));
    when(orderRepository.save(any(LaundryOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

    com.laundrygo.dto.PickupOrderRequest req = new com.laundrygo.dto.PickupOrderRequest();
    req.setPaymentMethod("CARD");
    req.setLostWeightKg(1);
    LaundryOrder picked = customService.pickupOrder(90L, req);

    assertThat(picked.getCompensationAmount()).isEqualTo(37000);
    assertThat(picked.getWashFee()).isEqualTo(111000);
    assertThat(picked.getStorageFee()).isZero();
    assertThat(picked.getPointsEarned()).isEqualTo(14);
    assertThat(picked.getPickedUpDate()).isEqualTo(LocalDate.of(2027, 8, 15));
    assertThat(customCustomer.getPoints()).isEqualTo(19);
  }

  @Test
  void getCustomerReport_aggregatesPickedUpOrdersInInclusiveRangeSortedByCustomerIdAsc() throws Exception {
    Customer c1 = customer(1L, "Nguyen Thi Lan", 40);
    Customer c2 = customer(2L, "Tran Van Hung", 12);
    Customer c5 = customer(5L, "Vo Thu Trang", 8);
    Customer c6 = customer(6L, "Dang Gia Bao", 60);
    ServiceType wf = service(1L, ServiceCode.WASH_FOLD, 20000);

    LaundryOrder o17 = pickedUpOrder(17L, c5, wf, 180000, 0, 0, LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 12));
    LaundryOrder o18 = pickedUpOrder(18L, c6, wf, 180000, 0, 33000, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 14));
    LaundryOrder o19 = pickedUpOrder(19L, c1, wf, 150000, 0, 0, LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 13));
    LaundryOrder o20 = pickedUpOrder(20L, c2, wf, 60000, 6000, 15000, LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 19));
    LaundryOrder o21 = pickedUpOrder(21L, c5, wf, 90000, 0, 0, LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 11));
    LaundryOrder o22 = pickedUpOrder(22L, c6, wf, 80000, 0, 6000, LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 8));
    LaundryOrder readyNotPicked = readyOrder(12L, c6, wf, 7, 140000, LocalDate.of(2026, 12, 22));

    when(orderRepository.findAllByOrderByIdAsc()).thenReturn(List.of(readyNotPicked, o17, o18, o19, o20, o21, o22));

    mockMvc.perform(get("/api/reports/customers").param("from", "2026-12-10").param("to", "2026-12-21"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.customers.length()").value(4))
        .andExpect(jsonPath("$.customers[0].customerId").value(1))
        .andExpect(jsonPath("$.customers[0].pickedUpOrderCount").value(1))
        .andExpect(jsonPath("$.customers[0].lateOrderCount").value(0))
        .andExpect(jsonPath("$.customers[0].totalAmount").value(150000))
        .andExpect(jsonPath("$.customers[1].customerId").value(2))
        .andExpect(jsonPath("$.customers[1].pickedUpOrderCount").value(1))
        .andExpect(jsonPath("$.customers[1].lateOrderCount").value(1))
        .andExpect(jsonPath("$.customers[1].totalAmount").value(81000))
        .andExpect(jsonPath("$.customers[2].customerId").value(5))
        .andExpect(jsonPath("$.customers[2].pickedUpOrderCount").value(2))
        .andExpect(jsonPath("$.customers[2].lateOrderCount").value(0))
        .andExpect(jsonPath("$.customers[2].totalAmount").value(270000))
        .andExpect(jsonPath("$.customers[3].customerId").value(6))
        .andExpect(jsonPath("$.customers[3].pickedUpOrderCount").value(1))
        .andExpect(jsonPath("$.customers[3].lateOrderCount").value(1))
        .andExpect(jsonPath("$.customers[3].totalAmount").value(213000));

    // Single-day range from == to
    mockMvc.perform(get("/api/reports/customers").param("from", "2026-12-12").param("to", "2026-12-12"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.customers.length()").value(1))
        .andExpect(jsonPath("$.customers[0].customerId").value(5));

    // Valid range with no matching PICKED_UP orders -> empty list []
    mockMvc.perform(get("/api/reports/customers").param("from", "2026-11-01").param("to", "2026-11-30"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.customers.length()").value(0));

    // Invalid params -> 400
    mockMvc.perform(get("/api/reports/customers").param("from", "2026-12-10"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/customers").param("from", "2026-04-31").param("to", "2026-12-10"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/customers").param("from", "2026-12-22").param("to", "2026-12-10"))
        .andExpect(status().isBadRequest());
  }
}
