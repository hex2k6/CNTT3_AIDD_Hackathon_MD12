# LaundryGo Orders Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix order filtering bugs and build complete service filtering, mark-ready, paid rescheduling with persistent MySQL history, order pickup with partial-loss compensation (Option A), and customer pickup reporting across Spring Boot, MySQL, and React.

**Architecture:** Extend the existing `OrderController`/`OrderService` structure with JPA `ddl-auto=update`-compatible schema additions (three nullable columns on `laundry_orders` and a new `reschedule_logs` entity table so original `database/init.sql` and hidden grading datasets work unmodified), a dedicated `ReportController` for customer pickup aggregation, and a single-screen React workflow in `App.jsx`.

**Tech Stack:** Java 17, Spring Boot 3.3.5 (Spring Web, Spring Data JPA, JUnit 5, Mockito, MockMvc), MySQL 8, React 18, Vite 5.

**Spec:** `docs/superpowers/specs/2026-12-18-laundrygo-orders-design.md` (accompanied by `AGENTS.md`).

## Global Constraints

- Do NOT modify `sample-agent.diff`, `laundrygo-orders/database/init.sql`, or `LAUNDRYGO_TODAY=2026-12-22` in `laundrygo-orders/.env`.
- Never commit `.env`, `backend/build/`, `backend/.gradle/`, `backend/bin/`, `frontend/node_modules/`, `frontend/dist/`, or `*.pdf`.
- All new file, class, method, variable, JSON field, table, and column names must be meaningful English; UI labels in `App.jsx` use Vietnamese.
- All money (VND), weights (kg), day counts, and loyalty points must use integer arithmetic (`int` / `Integer`); loyalty points divide by `10000` using integer floor division (`washFee / 10000`).
- Zero hardcoding of `2026-12-22`, `20000`/`45000`/`30000`, `30`/`12`/`20`, or sample order/customer IDs; always read `getToday()` and `ServiceType` fields dynamically.
- All new columns on `LaundryOrder` (`payment_method`, `lost_weight_kg`, `compensation_amount`) must be nullable (`@Column(..., nullable = true)`) so Hibernate `ddl-auto=update` alters existing `init.sql` tables cleanly on startup.
- All error responses must return `{ "error": "<message>" }` with HTTP `400` (invalid input), `404` (not found), or `409` (status/date/limit/capacity conflict) — never `500` for bad client input.

## Review Focus

- Non-numeric `@PathVariable` IDs (e.g. `POST /api/orders/abc/ready` or `GET /api/orders/abc`) must return `400` `{ "error": "..." }` instead of Spring's default error body (pinned in Task 1).
- Non-existent calendar dates matching `YYYY-MM-DD` regex such as `2026-02-29` or `2026-04-31` in `washDate`, `newWashDate`, `from`, or `to` must return `400` `{ "error": "..." }` (pinned in Task 1 & Task 3).
- Rescheduling an old `READY`/`PICKED_UP`/`CANCELLED` order to a date more than 5 days after its `washDate` must return `409 Conflict` (invalid status) rather than `400 Bad Request` (movedDays > 5) (pinned in Task 2).
- Sending `lostWeightKg` equal to `weightKg` (total loss, including `lostWeightKg = 1` on a `1 kg` order) or negative `lostWeightKg` on `POST /api/orders/{id}/pickup` must return `400 Bad Request` without mutating order or customer points (pinned in Task 3).
- Custom non-sample `configuredToday`, `pricePerKg`, and `dailyCapacityKg` values must compute fees, capacity, deadlines, and points accurately without relying on `init.sql` constants (pinned in Task 2 & Task 3).

---

## File Map

- **Modify:** `laundrygo-orders/backend/src/main/java/com/laundrygo/exception/GlobalExceptionHandler.java` — handle `MethodArgumentTypeMismatchException` and `MissingServletRequestParameterException` as `400 { "error": "..." }`.
- **Create:** `laundrygo-orders/backend/src/main/java/com/laundrygo/model/PaymentMethod.java` — enum `CASH`, `CARD`.
- **Modify:** `laundrygo-orders/backend/src/main/java/com/laundrygo/model/LaundryOrder.java` — add nullable `paymentMethod`, `lostWeightKg`, `compensationAmount` columns and getters/setters.
- **Create:** `laundrygo-orders/backend/src/main/java/com/laundrygo/model/RescheduleLog.java` — JPA `@Entity` mapped to `reschedule_logs`.
- **Create:** `laundrygo-orders/backend/src/main/java/com/laundrygo/repository/RescheduleLogRepository.java` — `findByOrderIdOrderByIdAsc(Long orderId)`.
- **Create:** `laundrygo-orders/backend/src/main/java/com/laundrygo/dto/RescheduleOrderRequest.java` — `{ String newWashDate }`.
- **Create:** `laundrygo-orders/backend/src/main/java/com/laundrygo/dto/PickupOrderRequest.java` — `{ String paymentMethod, Integer lostWeightKg }`.
- **Create:** `laundrygo-orders/backend/src/main/java/com/laundrygo/dto/CustomerReportItem.java` — `{ Long customerId, String customerName, int pickedUpOrderCount, int lateOrderCount, int totalAmount }`.
- **Modify:** `laundrygo-orders/backend/src/main/java/com/laundrygo/service/OrderService.java` — filtering with `serviceType` & `400` validation, `markReady`, `calculateHoldingFee`, `getOrderDetail`, `rescheduleOrder`, `pickupOrder`, `getCustomerReport`.
- **Modify:** `laundrygo-orders/backend/src/main/java/com/laundrygo/controller/OrderController.java` — `serviceType` query param, `GET /{id}`, `POST /{id}/ready`, `POST /{id}/reschedule`, `POST /{id}/pickup`.
- **Create:** `laundrygo-orders/backend/src/main/java/com/laundrygo/controller/ReportController.java` — `GET /api/reports/customers`.
- **Create:** `laundrygo-orders/backend/src/test/java/com/laundrygo/OrderFeature41Test.java` — JUnit 5 + MockMvc tests for 4.1.
- **Create:** `laundrygo-orders/backend/src/test/java/com/laundrygo/OrderFeature42Test.java` — JUnit 5 + MockMvc tests for 4.2.
- **Create:** `laundrygo-orders/backend/src/test/java/com/laundrygo/OrderFeature43Test.java` — JUnit 5 + MockMvc tests for 4.3.
- **Modify:** `laundrygo-orders/frontend/src/api/ordersApi.js` — client helpers for all new endpoints.
- **Modify:** `laundrygo-orders/frontend/src/App.jsx` — service filter, order action buttons & inline forms (ready, reschedule, history, pickup + optional partial loss), customer points display, and customer report view.
- **Modify:** `laundrygo-orders/frontend/src/styles.css` — layout classes for inline action panels, badges, and report controls.
- **Modify:** `submission.md` — live verification outputs, 3 `sample-agent.diff` bug analyses, and Git/build audit.

---

### Task 1: Section 4.1 – Filter Validation, Service Type Filter & Mark Ready (Backend)

**Files:**
- Modify: `laundrygo-orders/backend/src/main/java/com/laundrygo/exception/GlobalExceptionHandler.java`
- Modify: `laundrygo-orders/backend/src/main/java/com/laundrygo/service/OrderService.java`
- Modify: `laundrygo-orders/backend/src/main/java/com/laundrygo/controller/OrderController.java`
- Test: `laundrygo-orders/backend/src/test/java/com/laundrygo/OrderFeature41Test.java`

**Interfaces:**
- Consumes: existing `OrderStatus`, `ServiceCode`, `LaundryOrderRepository.findAllByOrderByIdAsc()`, `OrderService.parseStrictDate(String, String)`.
- Produces:
  - `OrderService.listOrders(String statusFilter, String serviceTypeFilter, String washDateFilter) -> List<LaundryOrder>`
  - `OrderService.markReady(Long orderId) -> LaundryOrder`
  - `GET /api/orders?status=&serviceType=&washDate=` -> `200 { "orders": [...] }` or `400 { "error": "..." }`
  - `POST /api/orders/{id}/ready` -> `200 { "order": {...} }` or `400`/`404`/`409 { "error": "..." }`

- [ ] **Step 1: Write failing tests in `OrderFeature41Test.java`**

Cover with Mockito + MockMvc (`@WebMvcTest({OrderController.class, GlobalExceptionHandler.class})`):
- `listOrders_combinesStatusServiceTypeAndWashDate` (`status=RECEIVED`, `serviceType=WASH_FOLD`, `washDate=2026-12-27` returns matching orders sorted by `id` asc)
- `listOrders_rejectsInvalidStatusServiceTypeAndImpossibleDatesWith400` (`?status=DONE`, `?serviceType=IRON`, `?washDate=2026-13-01`, `?washDate=2026-02-29` all return HTTP `400` with non-empty JSON `$.error`)
- `markReady_marksReceivedOrderOnOrBeforeTodayAndSetsPickupDeadlineTodayPlus2` (`washDate=2026-12-21` and `washDate=2026-12-22` with `today=2026-12-22` -> `status=READY`, `pickupDeadline=2026-12-24`)
- `markReady_rejectsFutureWashDateWrongStatusNonExistentAndNonNumericId` (`washDate=2026-12-24` -> `409`; `status=READY`/`CANCELLED` -> `409`; missing ID `999` -> `404`; `/api/orders/abc/ready` -> `400` with `$.error`)

- [ ] **Step 2: Run tests to verify failure**

Run (in `laundrygo-orders/backend`): `.\gradlew.bat test --tests com.laundrygo.OrderFeature41Test`
Expected: FAIL (compile error on 3-arg `listOrders` and missing `markReady`).

- [ ] **Step 3: Implement error handlers, 3-filter `listOrders`, and `markReady`**

- In `GlobalExceptionHandler.java`: add `@ExceptionHandler(MethodArgumentTypeMismatchException.class)` and `@ExceptionHandler(MissingServletRequestParameterException.class)` returning `HttpStatus.BAD_REQUEST` with `new ApiErrorResponse(...)`.
- In `OrderService.java`:
  - Update `listOrders(String statusFilter, String serviceTypeFilter, String washDateFilter)`: catch `IllegalArgumentException` on `OrderStatus.valueOf` and `ServiceCode.valueOf` and throw `ApiException(HttpStatus.BAD_REQUEST, ...)`; parse `washDateFilter` with `parseStrictDate(washDateFilter, "washDate")`; filter stream with AND semantics.
  - Add `public static final int FREE_PICKUP_DAYS = 2;` and `markReady(Long orderId)`: lookup order (`404`), check `status == OrderStatus.RECEIVED` (`409`), check `!order.getWashDate().isAfter(today)` (`409`), set `status = OrderStatus.READY` and `pickupDeadline = today.plusDays(FREE_PICKUP_DAYS)`, save and return.
- In `OrderController.java`: add `@RequestParam(required = false) String serviceType` to `listOrders`, and add `@PostMapping("/{id}/ready") public Map<String, LaundryOrder> markReady(@PathVariable Long id)`.

- [ ] **Step 4: Run tests to verify they pass**

Run (in `laundrygo-orders/backend`): `.\gradlew.bat test --tests com.laundrygo.OrderFeature41Test`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit Section 4.1 Backend**

```powershell
git add laundrygo-orders/backend/src/main/java/com/laundrygo/exception/GlobalExceptionHandler.java laundrygo-orders/backend/src/main/java/com/laundrygo/service/OrderService.java laundrygo-orders/backend/src/main/java/com/laundrygo/controller/OrderController.java laundrygo-orders/backend/src/test/java/com/laundrygo/OrderFeature41Test.java
git commit -m "feat(orders): fix filter validation, add serviceType filter and mark ready"
```

---

### Task 2: Section 4.2 – Paid Order Rescheduling & MySQL History (Backend)

**Files:**
- Create: `laundrygo-orders/backend/src/main/java/com/laundrygo/model/RescheduleLog.java`
- Create: `laundrygo-orders/backend/src/main/java/com/laundrygo/repository/RescheduleLogRepository.java`
- Create: `laundrygo-orders/backend/src/main/java/com/laundrygo/dto/RescheduleOrderRequest.java`
- Modify: `laundrygo-orders/backend/src/main/java/com/laundrygo/service/OrderService.java`
- Modify: `laundrygo-orders/backend/src/main/java/com/laundrygo/controller/OrderController.java`
- Test: `laundrygo-orders/backend/src/test/java/com/laundrygo/OrderFeature42Test.java`

**Interfaces:**
- Consumes: Task 1 `OrderService`, `OrderController`, `GlobalExceptionHandler`.
- Produces:
  - `RescheduleLog` entity (`@Table(name = "reschedule_logs")`: `Long id`, `Long orderId`, `LocalDate oldWashDate`, `LocalDate newWashDate`, `int movedDays`, `int fee`, `LocalDate rescheduledDate`)
  - `RescheduleLogRepository.findByOrderIdOrderByIdAsc(Long orderId) -> List<RescheduleLog>`
  - `OrderService.calculateHoldingFee(int days) -> int` (`days <= 0 ? 0 : 6000 + (days - 1) * 9000`)
  - `OrderService.getOrderDetail(Long orderId) -> Map<String, Object>` (`{ "order": LaundryOrder, "history": List<RescheduleLog> }`)
  - `OrderService.rescheduleOrder(Long orderId, String rawNewWashDate) -> Map<String, Object>` (`{ "order": LaundryOrder, "fee": int, "history": List<RescheduleLog> }`)
  - `GET /api/orders/{id}` and `POST /api/orders/{id}/reschedule`

- [ ] **Step 1: Write failing tests in `OrderFeature42Test.java`**

Cover unit + MockMvc scenarios:
- `rescheduleOrder_calculatesExactFeesFor1And3And5DaysAndAccumulatesFee` (`1` day -> `6000`; `3` days -> `24000`; `5` days -> `42000`; order starting with `rescheduleCount=1, rescheduleFee=6000` moved `2` days -> `fee=15000, rescheduleCount=2, rescheduleFee=21000`, saves `RescheduleLog` with `rescheduledDate=today`)
- `rescheduleOrder_allowsExactCapacityMatchAndIgnoresCancelledOrders` (existing `27 kg` + `3 kg` = `30/30 kg` -> `200`; `CANCELLED` order excluded from booked kg; `27 kg` + `4 kg` = `31 > 30` -> `409` and `washDate` unchanged)
- `rescheduleOrder_enforcesValidationPrecedence404Then409StatusThen400DateThen409TodayThen400RangeThen409Limit` (missing ID -> `404`; `READY` order from `2026-12-16` moved to `2026-12-25` (9 days) -> `409` not `400`; `CANCELLED` order `#10` -> `409`; invalid `newWashDate="2026-13-01"` or `null` -> `400`; `washDate == today` or `< today` -> `409`; `newWashDate <= washDate` or `movedDays == 6` -> `400`; `rescheduleCount == 2` -> `409`)
- `rescheduleOrder_worksWithCustomDynamicTodayAndCapacity` (`configuredToday="2027-05-10"`, `dailyCapacityKg=15`)
- `getOrderDetail_returnsOrderAndPersistedHistoryOr404`

- [ ] **Step 2: Run tests to verify failure**

Run (in `laundrygo-orders/backend`): `.\gradlew.bat test --tests com.laundrygo.OrderFeature42Test`
Expected: FAIL (missing classes and methods).

- [ ] **Step 3: Implement `RescheduleLog`, `RescheduleLogRepository`, `RescheduleOrderRequest`, and service/controller methods**

- Create `RescheduleLog.java`, `RescheduleLogRepository.java`, and `RescheduleOrderRequest.java` matching the spec signatures.
- Inject `RescheduleLogRepository` into `OrderService` (update `OrderFeature41Test` constructor call if needed).
- Implement `calculateHoldingFee(int days)`: `if (days <= 0) return 0; return 6000 + (days - 1) * 9000;`.
- Implement `getOrderDetail(Long orderId)` and `@Transactional rescheduleOrder(Long orderId, String rawNewWashDate)` following the exact 7-step precedence in Spec Section 5.3.
- Add `@GetMapping("/{id}")` and `@PostMapping("/{id}/reschedule")` (with `@RequestBody(required = false) RescheduleOrderRequest request`) in `OrderController.java`.

- [ ] **Step 4: Run all backend tests to verify they pass**

Run (in `laundrygo-orders/backend`): `.\gradlew.bat test`
Expected: `BUILD SUCCESSFUL` (both `OrderFeature41Test` and `OrderFeature42Test` pass).

- [ ] **Step 5: Commit Section 4.2 Backend**

```powershell
git add laundrygo-orders/backend/src/main/java/com/laundrygo/model/RescheduleLog.java laundrygo-orders/backend/src/main/java/com/laundrygo/repository/RescheduleLogRepository.java laundrygo-orders/backend/src/main/java/com/laundrygo/dto/RescheduleOrderRequest.java laundrygo-orders/backend/src/main/java/com/laundrygo/service/OrderService.java laundrygo-orders/backend/src/main/java/com/laundrygo/controller/OrderController.java laundrygo-orders/backend/src/test/java/com/laundrygo/
git commit -m "feat(reschedule): add paid order rescheduling and MySQL reschedule history"
```

---

### Task 3: Section 4.3 – Order Pickup, Partial Loss Rule (Option A) & Customer Report (Backend)

**Files:**
- Create: `laundrygo-orders/backend/src/main/java/com/laundrygo/model/PaymentMethod.java`
- Modify: `laundrygo-orders/backend/src/main/java/com/laundrygo/model/LaundryOrder.java`
- Create: `laundrygo-orders/backend/src/main/java/com/laundrygo/dto/PickupOrderRequest.java`
- Create: `laundrygo-orders/backend/src/main/java/com/laundrygo/dto/CustomerReportItem.java`
- Create: `laundrygo-orders/backend/src/main/java/com/laundrygo/controller/ReportController.java`
- Modify: `laundrygo-orders/backend/src/main/java/com/laundrygo/service/OrderService.java`
- Modify: `laundrygo-orders/backend/src/main/java/com/laundrygo/controller/OrderController.java`
- Test: `laundrygo-orders/backend/src/test/java/com/laundrygo/OrderFeature43Test.java`

**Interfaces:**
- Consumes: Task 2 `OrderService.calculateHoldingFee(int)`.
- Produces:
  - `PaymentMethod` enum (`CASH`, `CARD`)
  - `LaundryOrder` fields: `PaymentMethod paymentMethod`, `Integer lostWeightKg`, `Integer compensationAmount` (all `@Column(..., nullable = true)`)
  - `OrderService.pickupOrder(Long orderId, PickupOrderRequest request) -> LaundryOrder`
  - `OrderService.getCustomerReport(String rawFrom, String rawTo) -> Map<String, Object>` (`{ "from": String, "to": String, "customers": List<CustomerReportItem> }`)
  - `POST /api/orders/{id}/pickup` -> `200 { "order": LaundryOrder }`
  - `GET /api/reports/customers?from=&to=` -> `200 { "from": "...", "to": "...", "customers": [...] }`

- [ ] **Step 1: Write failing tests in `OrderFeature43Test.java`**

Cover all normal pickup, partial-loss Option A, post-pickup transitions, and customer report cases:
- `pickupOrder_onOrBeforeDeadlineChargesZeroStorageAndAwardsFloorPointsToCustomer` (`washFee=135000`, `pickupDeadline=2026-12-22 == today` -> `storageFee=0`, `pointsEarned=13`, customer points `40 -> 53`, `paymentMethod=CASH`, `status=PICKED_UP`, `pickedUpDate=2026-12-22`)
- `pickupOrder_late1DayAndCappedAtWashFeeAwardsZeroPoints` (`lateDays=1` -> `storageFee=6000, pointsEarned=0`; `#15` `washFee=40000`, `lateDays=7` raw `60000` -> capped `storageFee=40000, pointsEarned=0`)
- `pickupOrder_partialLossOptionADeductsLostKgWaivesStorageAndGrantsOriginalGoodwillPoints` (Spec 5.5 exact case: `weightKg=6`, `pricePerKg=30000`, `washFee=180000`, `pickupDeadline=2026-12-18` late 4 days, customer `points=12`, `{ paymentMethod: "CARD", lostWeightKg: 2 }` -> `lostWeightKg=2`, `compensationAmount=60000`, `washFee=120000`, `storageFee=0`, `pointsEarned=18`, customer `points=30`)
- `pickupOrder_rejectsInvalidInputsStatusesAndPostPickupActions` (missing ID -> `404`; `RECEIVED`/`PICKED_UP`/`CANCELLED` -> `409`; missing/invalid `paymentMethod` -> `400`; `lostWeightKg=-1` or `lostWeightKg == weightKg` (including `1` on `1 kg` order) -> `400`; calling `markReady` or `rescheduleOrder` on `PICKED_UP` order -> `409`)
- `getCustomerReport_aggregatesPickedUpOrdersInInclusiveRangeSortedByCustomerIdAsc` (`2026-12-10` to `2026-12-21` reproduces exact 4 rows from PDF sample: customer `1` `[1, 0, 150000]`, customer `2` `[1, 1, 81000]`, customer `5` `[2, 0, 270000]`, customer `6` `[1, 1, 213000]`; single-day `from == to` works; empty range returns `[]`; missing `from`/`to`, invalid date `2026-04-31`, or `from > to` -> `400`)

- [ ] **Step 2: Run tests to verify failure**

Run (in `laundrygo-orders/backend`): `.\gradlew.bat test --tests com.laundrygo.OrderFeature43Test`
Expected: FAIL (missing classes and methods).

- [ ] **Step 3: Implement `PaymentMethod`, `LaundryOrder` fields, `pickupOrder`, and `ReportController` / `getCustomerReport`**

- Create `PaymentMethod.java`, `PickupOrderRequest.java`, `CustomerReportItem.java`, and `ReportController.java`.
- Add nullable `@Enumerated(EnumType.STRING) @Column(name = "payment_method", length = 20) private PaymentMethod paymentMethod;`, `@Column(name = "lost_weight_kg") private Integer lostWeightKg;`, and `@Column(name = "compensation_amount") private Integer compensationAmount;` to `LaundryOrder.java`.
- Implement `@Transactional pickupOrder(Long orderId, PickupOrderRequest request)` and `getCustomerReport(String rawFrom, String rawTo)` in `OrderService.java` matching Spec Sections 5.4 & 5.5 (dynamic `order.getServiceType().getPricePerKg()`, integer division `/ 10000`, `order.getPickedUpDate().isAfter(order.getPickupDeadline())` for late order count).
- Add `@PostMapping("/{id}/pickup")` (with `@RequestBody(required = false) PickupOrderRequest request`) in `OrderController.java`.

- [ ] **Step 4: Run full backend test suite**

Run (in `laundrygo-orders/backend`): `.\gradlew.bat test`
Expected: `BUILD SUCCESSFUL` (all tests in `OrderFeature41Test`, `OrderFeature42Test`, and `OrderFeature43Test` pass).

- [ ] **Step 5: Commit Section 4.3 Backend**

```powershell
git add laundrygo-orders/backend/
git commit -m "feat(pickup-report): add order pickup, partial loss handling, and customer report"
```

---

### Task 4: Frontend React UI for Sections 4.1, 4.2 & 4.3

**Files:**
- Modify: `laundrygo-orders/frontend/src/api/ordersApi.js`
- Modify: `laundrygo-orders/frontend/src/App.jsx`
- Modify: `laundrygo-orders/frontend/src/styles.css`

**Interfaces:**
- Consumes: Backend REST endpoints from Tasks 1–3 (`GET /api/orders`, `GET /api/orders/{id}`, `POST /api/orders/{id}/ready`, `POST /api/orders/{id}/reschedule`, `POST /api/orders/{id}/pickup`, `GET /api/reports/customers`, `GET /api/customers`, `GET /api/service-types`, `GET /api/health`).
- Produces: Production-buildable React SPA (`npm run build`) supporting all operations without page errors or lost state on reload.

- [ ] **Step 1: Add API client functions in `ordersApi.js`**

Update `fetchOrders({ status = "", serviceType = "", washDate = "" })` to include `serviceType` query param when non-empty, and export:
- `fetchOrderDetail(orderId)` -> `GET /api/orders/${orderId}`
- `markOrderReady(orderId)` -> `POST /api/orders/${orderId}/ready`
- `rescheduleOrder(orderId, newWashDate)` -> `POST /api/orders/${orderId}/reschedule`
- `pickupOrder(orderId, payload)` -> `POST /api/orders/${orderId}/pickup`
- `fetchCustomerReport(from, to)` -> `GET /api/reports/customers?from=...&to=...`

- [ ] **Step 2: Implement complete interactive UI in `App.jsx` and `styles.css`**

- Keep existing create-order form working identically while displaying `${customer.name} (${customer.points} điểm)` in the customer dropdown and refreshing `fetchCustomers()` after pickup.
- Add `serviceType` `<select>` ("Tất cả dịch vụ" + `serviceTypes`) and a "Xoá lọc" button in `.filter-row`, combining with `status` and `washDate`.
- Extend the orders table to display fees (`rescheduleFee`, `storageFee`, `compensationAmount` if `> 0`), `pickupDeadline` / `pickedUpDate`, `paymentMethod` / `pointsEarned`, and per-row action buttons:
  - **Giặt xong**: calls `markOrderReady(order.id)`, shows success/error banner, refreshes orders.
  - **Dời lịch**: opens an inline action panel for the selected order to pick `newWashDate` and submit `rescheduleOrder`, showing the single-move `fee` and refreshed `history`.
  - **Lịch sử**: calls `fetchOrderDetail(order.id)` directly from MySQL and renders the order's reschedule history table (`Ngày giặt cũ`, `Ngày giặt mới`, `Số ngày dời`, `Phí`, `Ngày thực hiện`) so reloading the browser (`F5`) and clicking **Lịch sử** always displays persisted MySQL rows.
  - **Lấy đồ**: opens an inline action panel to select `paymentMethod` (`CASH` / `CARD`) and optional `lostWeightKg` (default empty / `0` for normal pickup), submits `pickupOrder`, refreshes orders and customers, and shows `storageFee`, `pointsEarned`, and any partial-loss deduction in the banner.
- Add a **Báo cáo theo khách** card at the bottom with `from` and `to` date inputs (default `2026-12-10` and `2026-12-21`), a **Xem báo cáo** button calling `fetchCustomerReport(from, to)`, and a results table (`Mã khách`, `Tên khách`, `Số đơn đã lấy`, `Số đơn lấy trễ`, `Tổng tiền`).

- [ ] **Step 3: Verify Frontend production build**

Run (in `laundrygo-orders/frontend`): `npm install` (if `node_modules` missing) then `npm run build`
Expected: Vite build succeeds with exit code `0` and zero syntax/import errors.

- [ ] **Step 4: Commit Frontend UI**

```powershell
git add laundrygo-orders/frontend/src/
git commit -m "feat(frontend): add service filter, ready, reschedule history, pickup and customer report UI"
```

---

### Task 5: End-to-End Live Verification on MySQL & Submission Evidence (`submission.md`)

**Files:**
- Modify: `submission.md`

**Interfaces:**
- Consumes: Running MySQL 8 (`laundrygo_db` loaded from untouched `database/init.sql`), Backend on `http://localhost:8080`, Frontend on `http://localhost:5173`, untouched `sample-agent.diff`, and Git history from `a00019e`.
- Produces: Completed `submission.md` with authentic execution outputs and verified clean working tree.

- [ ] **Step 1: Reset MySQL with original `database/init.sql` and start Backend & Frontend**

- Ensure `.env` has valid local MySQL credentials and untouched `LAUNDRYGO_TODAY=2026-12-22`.
- Load `laundrygo-orders/database/init.sql` into MySQL, start `.\gradlew.bat bootRun` in `laundrygo-orders/backend`, and verify `GET http://localhost:8080/api/health` returns `{"ok":true,"today":"2026-12-22"}` and Hibernate creates `reschedule_logs` + alters `laundry_orders` cleanly.

- [ ] **Step 2: Execute & capture authentic live test cases for 4.1, 4.2, and 4.3**

Run real HTTP requests (and verify UI + browser reload behavior, zero console errors) against the live Backend + MySQL covering every required scenario in `submission.md`:
- **4.1:** invalid status (`?status=DONE` -> `400`), invalid date (`?washDate=2026-13-01` -> `400`), invalid service (`?serviceType=IRON` -> `400`), combined service + status filter (`?status=RECEIVED&serviceType=WASH_FOLD` -> `200`), mark ready `#3` (`washDate=2026-12-21` -> `200`, `pickupDeadline=2026-12-24`), mark ready `#2` (`washDate=2026-12-24` -> `409`), mark ready `#999` (`404`).
- **4.2:** reschedule 1–2 days (`#4` `12-23 -> 12-25` -> `fee=15000`), reschedule >= 3 days (`#7` `12-26 -> 12-29` -> `fee=24000`), capacity exceeded (`#5` `4 kg` to `2026-12-27` -> `409`), 3rd reschedule (`#6` -> `409`), invalid new date (`#2` to `2026-12-23` or `2026-12-30` -> `400`), today washDate (`#1` -> `409`), cancelled order (`#10` -> `409`), view persisted history (`GET /api/orders/4` -> `200` with `history`).
- **4.3:** on-time pickup with points (`#12` `CASH` -> `storageFee=0, pointsEarned=14`, customer `#6` points `60 -> 74`), late 1–2 days (`#13` `CARD` -> `storageFee=15000, pointsEarned=0`), late >= 3 days (`#14` or test order), storage fee capped at `washFee` (`#15` `CASH` -> `storageFee=40000`), pickup non-READY order (`#2` -> `409`), partial lost items Option A (on a `READY` order e.g. after marking `#1` ready or resetting `init.sql` and testing `#14` with `lostWeightKg=2` -> `washFee=120000, storageFee=0, pointsEarned=18`), customer report (`from=2026-12-10&to=2026-12-21` -> `200`), invalid report params (`from=2026-12-25&to=2026-12-10` -> `400`).

- [ ] **Step 3: Re-test fresh `init.sql` boot compatibility and run `.\gradlew.bat test` + `npm run build`**

Stop Backend, reload untouched `database/init.sql`, confirm Backend starts cleanly with `.\gradlew.bat bootRun`, run `.\gradlew.bat test` and `npm run build`.

- [ ] **Step 4: Fill `submission.md` completely and accurately**

Populate:
- Metadata (Exam 12, GitHub link `https://github.com/hex2k6/CNTT3_AIDD_Hackathon_MD12.git`, OS Windows, exact `java -version` and `node -v`).
- Section 1: paths to `AGENTS.md`, `docs/superpowers/specs/2026-12-18-laundrygo-orders-design.md` (specifically **Section 5.5** for partial lost items decision), and `docs/superpowers/plans/2026-12-18-laundrygo-orders.md`.
- Sections 2, 3, 4: exact commands executed and verbatim live outputs from Step 2.
- Section 5: exact 3 bugs in `sample-agent.diff` (`markReady` inverted date comparison, `rescheduleOrder` missing `RECEIVED` status check, `rescheduleOrder` double-counted `LOW_DAILY_HOLDING_FEE * movedDays` formula) with concrete `init.sql` examples and exact Java fixes.
- Section 6: verbatim outputs of `git log --oneline`, `git diff --stat a00019e HEAD`, `git status`, `npm run build`, and scope verification statement confirming `sample-agent.diff` and `database/init.sql` were untouched and no secret/build artifacts were committed.

- [ ] **Step 5: Final Commit & Git Cleanliness Check**

```powershell
git add submission.md
git commit -m "docs(submission): add live verification evidence and sample-agent diff review"
git status
git diff --stat a00019e HEAD
```
Expected: `nothing to commit, working tree clean`; `sample-agent.diff` and `laundrygo-orders/database/init.sql` absent from `git diff --stat a00019e HEAD`.
