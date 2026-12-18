# Đặc Tả Thiết Kế (Design Specification) – LaundryGo Orders (Đề 12)

- **Ngày lập:** 2026-12-18
- **Dự án:** `laundrygo-orders` (Backend Spring Boot 3 / Java 17 / MySQL 8 + Frontend React / Vite)
- **Tham chiếu quy ước:** `AGENTS.md`

---

## 1. Mục Đích & Lý Do (Intent & Why)

Tiệm giặt là **LaundryGo** đang vận hành ứng dụng nội bộ `laundrygo-orders` để nhân viên quầy quản lý đơn giặt hằng ngày. Hiện tại hệ thống mới dừng ở bước xem danh mục dịch vụ, xem khách hàng, tạo đơn mới (`RECEIVED`) và lọc đơn cơ bản (nhưng bộ lọc đang bị lỗi `500` khi truyền giá trị sai).

Thiết kế này hoàn thiện trọn vẹn vòng đời xử lý đơn giặt từ lúc nhận đồ đến lúc trả đồ và đối soát doanh thu:
1. Sửa triệt để lỗi lọc đơn, bổ sung lọc theo loại dịch vụ và đánh dấu **Giặt xong** (`RECEIVED -> READY`).
2. Hỗ trợ **Dời lịch giặt có tính phí** (kiểm soát giới hạn ngày, số lần dời, sức chứa máy và lưu vết lịch sử bền vững trong MySQL).
3. Hỗ trợ **Khách lấy đồ** (`READY -> PICKED_UP`), tính phí lưu kho có trần, tích điểm thưởng khách hàng, xử lý minh bạch trường hợp **đồ giặt bị thất lạc một phần**, và xuất **Báo cáo theo khách** theo khoảng ngày lấy đồ.

---

## 2. Mục Tiêu, Phạm Vi Không Làm & Phản Mục Tiêu (Goals, Non-Goals & Anti-Goals)

### 2.1. Mục tiêu (Goals)
- Đáp ứng chính xác 100% quy tắc nghiệp vụ, công thức tính phí/điểm và mã lỗi HTTP (`400`, `404`, `409`) cho cả 3 nhóm chức năng 4.1, 4.2, 4.3 trên Backend, MySQL và giao diện React.
- Giữ nguyên vẹn các chức năng đã có sẵn (tạo đơn, kiểm tra sức chứa, xem danh sách khách & dịch vụ, lọc trạng thái/ngày giặt hợp lệ).
- Chạy chính xác trên cả `database/init.sql` gốc lẫn bất kỳ bộ dữ liệu chấm khác của giảng viên (khác giá/kg, sức chứa, khách, số điểm, và ngày `LAUNDRYGO_TODAY`).

### 2.2. Phạm vi KHÔNG làm (Non-Goals / Out-of-Scope)
- **Không** xây dựng đăng nhập, xác thực hay phân quyền người dùng (Auth / RBAC).
- **Không** xây dựng chức năng tạo/sửa/xoá khách hàng hoặc chỉnh sửa danh mục dịch vụ (`service_types`).
- **Không** xây dựng API huỷ đơn (`CANCELLED`); trạng thái `CANCELLED` chỉ tồn tại từ dữ liệu CSDL để kiểm tra quy tắc sức chứa và chặn thao tác.
- **Không** xây dựng chức năng tiêu dùng/quy đổi điểm thưởng (`points`) để giảm giá đơn hàng.
- **Không** tích hợp cổng thanh toán thẻ thực tế; `paymentMethod` (`CASH` / `CARD`) chỉ dùng để ghi nhận hình thức thanh toán vào đơn.
- **Không** chỉnh sửa `database/init.sql`, `sample-agent.diff`, hoặc giá trị `LAUNDRYGO_TODAY` trong `.env`.

### 2.3. Phản mục tiêu (Anti-Goals – Điều coi là thất bại dù chạy được trên dữ liệu mẫu)
- Viết cứng (hardcode) ngày `2026-12-22`, đơn giá `20000`/`45000`/`30000`, sức chứa `30`/`12`/`20`, hoặc ID đơn/khách cụ thể.
- Thêm cột `NOT NULL` không có giá trị mặc định an toàn khiến Hibernate `ddl-auto=update` lỗi khi khởi động trên `init.sql` gốc có sẵn 22 dòng dữ liệu.
- Lưu lịch sử dời lịch trong bộ nhớ tạm (RAM / React state) khiến tải lại trang hoặc khởi động lại Backend bị mất lịch sử.
- Đếm số dòng trong bảng lịch sử thay vì đọc `order.rescheduleCount` (làm sai các đơn có sẵn `reschedule_count > 0` từ `init.sql` như đơn `#6`, `#16`).
- Để lọt mã lỗi `500` hoặc định dạng lỗi mặc định của Spring không có trường `{ "error": "..." }` khi đầu vào không hợp lệ.

---

## 3. Ràng Buộc Hệ Thống (Constraints)

1. **Ngày hệ thống (`TODAY`):** Luôn lấy từ `OrderService.getToday()` (đọc cấu hình `laundrygo.today` từ `LAUNDRYGO_TODAY`, mặc định `2026-12-22`).
2. **Kiểu số:** Mọi khoản tiền (VND), số kg, số ngày, và điểm thưởng là số nguyên (`int`).
3. **Công thức phí giữ đồ dùng chung cho $n$ ngày ($n \ge 1$):**
   - $n \le 0 \Rightarrow 0$ VND.
   - $n \ge 1 \Rightarrow 6000 + (n - 1) \times 9000$ VND.
4. **Sức chứa máy theo ngày:** Tính tổng `weightKg` của các đơn có cùng `serviceType` và cùng `washDate` với `status != CANCELLED` (không tính chính đơn đang dời). Tổng sau khi thêm `<= dailyCapacityKg` là hợp lệ; `> dailyCapacityKg` trả `409`.
5. **Nạp lại CSDL:** Mỗi lần chạy `init.sql` sẽ `DROP DATABASE laundrygo_db` (xoá mọi bảng). Khi bật lại Backend, Hibernate (`spring.jpa.hibernate.ddl-auto=update`) phải tự động tạo lại bảng lịch sử và các cột mở rộng mà không cần can thiệp SQL thủ công.

---

## 4. Các Phương Án Kiến Trúc Đã Cân Nhắc (Approaches)

### Hướng 1 (Đã chọn): Mở rộng đồng nhất trên kiến trúc Starter-Kit
- **Mô tả:** Mở rộng trực tiếp `OrderController` (`/api/orders`, `/{id}`, `/{id}/ready`, `/{id}/reschedule`, `/{id}/pickup` tích hợp trường tuỳ chọn `lostWeightKg`) và `OrderService`; thêm entity `RescheduleLog` (`reschedule_logs`) + `ReportController` (`GET /api/reports/customers`). Trên Frontend, hiển thị toàn bộ bộ lọc, bảng đơn kèm nút thao tác trực tiếp, khu vực dời lịch/xem lịch sử/lấy đồ và bảng báo cáo trên cùng một màn hình `App.jsx`.
- **Ưu điểm:** Bám sát cấu trúc hiện có của `laundrygo-orders`, số tệp thay đổi tối giản (`git diff --stat` rất gọn, không lan ngoài phạm vi), dùng chung 1 luồng xử lý lấy đồ nên không trùng lặp logic, kiểm thử trực quan trên một trang duy nhất.
- **Nhược điểm:** `OrderService` và `App.jsx` dài hơn một chút (vẫn dưới ~350 dòng, rất dễ đọc).

### Hướng 2 (Loại bỏ): Tách nhiều Service/Endpoint riêng & giao diện đa Tab
- **Mô tả:** Tách 2 API `/pickup` và `/pickup-partial-loss`, tách nhiều lớp Service (`RescheduleService`, `PickupService`, `ReportService`) và chia giao diện React thành nhiều Tab/Component rời.
- **Lý do không chọn:** Tăng số lượng tệp ngoài mức cần thiết cho quy mô ứng dụng nội bộ, dễ trùng lặp quy tắc kiểm tra trạng thái/điểm thưởng giữa 2 API lấy đồ và tốn thêm thao tác chuyển Tab khi vận hành/chấm bài.

---

## 5. Thiết Kế Chi Tiết CSDL, API & Nghiệp Vụ

### 5.1. Thiết kế CSDL & JPA Entities

#### A. Mở rộng bảng `laundry_orders` (`LaundryOrder.java`)
Giữ nguyên toàn bộ các cột hiện có và bổ sung 3 cột **cho phép `NULL`** (tương thích 100% với `init.sql` gốc khi Hibernate chạy `ALTER TABLE`):

| Tên cột MySQL | Thuộc tính Java | Kiểu dữ liệu | Ràng buộc | Ý nghĩa |
|---|---|---|---|---|
| `payment_method` | `paymentMethod` | `PaymentMethod` (`VARCHAR(20)`) | `NULL` | `CASH` hoặc `CARD` khi đơn chuyển sang `PICKED_UP`. |
| `lost_weight_kg` | `lostWeightKg` | `Integer` (`INT`) | `NULL` | `[Builder Call]` Số kg đồ bị thất lạc một phần khi lấy đồ (`null` hoặc `0` nếu đủ đồ). |
| `compensation_amount` | `compensationAmount` | `Integer` (`INT`) | `NULL` | `[Builder Call]` Số tiền đã khấu trừ/giảm cho khách do thất lạc một phần (`null` hoặc `0` nếu đủ đồ). |

Enum mới `PaymentMethod`: `CASH`, `CARD`.

#### B. Bảng mới `reschedule_logs` (`RescheduleLog.java`)
Lưu lịch sử mỗi lần dời lịch giặt thành công:

| Tên cột MySQL | Thuộc tính Java | Kiểu dữ liệu | Ràng buộc | Ý nghĩa |
|---|---|---|---|---|
| `id` | `id` | `Long` (`BIGINT`) | `PK, AUTO_INCREMENT` | Khóa chính tăng dần. |
| `order_id` | `orderId` | `Long` (`BIGINT`) | `NOT NULL` | Mã đơn giặt (`laundry_orders.id`). |
| `old_wash_date` | `oldWashDate` | `LocalDate` (`DATE`) | `NOT NULL` | Ngày giặt trước khi dời. |
| `new_wash_date` | `newWashDate` | `LocalDate` (`DATE`) | `NOT NULL` | Ngày giặt mới sau khi dời. |
| `moved_days` | `movedDays` | `int` (`INT`) | `NOT NULL` | Số ngày dời (`newWashDate - oldWashDate`, từ `1..5`). |
| `fee` | `fee` | `int` (`INT`) | `NOT NULL` | Phí của riêng lần dời này (VND). |
| `rescheduled_date` | `rescheduledDate` | `LocalDate` (`DATE`) | `NOT NULL` | Ngày thực hiện thao tác dời (`= TODAY`). |

Repository `RescheduleLogRepository`: `List<RescheduleLog> findByOrderIdOrderByIdAsc(Long orderId)`.

---

### 5.2. Đặc tả chi tiết Mục 4.1 – Lọc đơn, Lọc theo dịch vụ & Giặt xong

#### 1) `GET /api/orders?status={status}&serviceType={serviceType}&washDate={washDate}`
- **Đầu vào:** Ba query params đều tuỳ chọn (`required = false`). Nếu tham số là `null` hoặc chuỗi rỗng `""` thì bỏ qua điều kiện lọc đó.
- **Kiểm tra hợp lệ (`400 Bad Request`):**
  - `status` khác rỗng và không khớp chính xác `OrderStatus` (`RECEIVED`, `READY`, `PICKED_UP`, `CANCELLED`) $\rightarrow$ `400` `{ "error": "Invalid status filter" }`.
  - `serviceType` khác rỗng và không khớp chính xác `ServiceCode` (`WASH_FOLD`, `DRY_CLEAN`, `BEDDING`) $\rightarrow$ `400` `{ "error": "Invalid serviceType filter" }`.
  - `washDate` khác rỗng và không qua được `parseStrictDate` (sai mẫu `^\d{4}-\d{2}-\d{2}$` hoặc ngày lịch không tồn tại như `2026-13-01`, `2026-02-29`) $\rightarrow$ `400` `{ "error": "..." }`.
- **Xử lý:** Lấy danh sách đơn sắp xếp theo `id` tăng dần, lọc đồng thời (AND) theo các tham số hợp lệ đã truyền.
- **Phản hồi `200 OK`:** `{ "orders": [ ... ] }`.

#### 2) `POST /api/orders/{id}/ready` (Đánh dấu Giặt xong)
- **Thứ tự kiểm tra:**
  1. Không tìm thấy đơn `id` $\rightarrow$ `404` `{ "error": "Order not found" }`.
  2. `order.status != OrderStatus.RECEIVED` $\rightarrow$ `409` `{ "error": "Only RECEIVED orders can be marked ready" }`.
  3. `order.washDate.isAfter(today)` (`washDate > TODAY`, chưa tới ngày giặt) $\rightarrow$ `409` `{ "error": "Order cannot be marked ready before its wash date" }`.
- **Xử lý khi hợp lệ (`status == RECEIVED` và `washDate <= TODAY`):**
  - `order.status = OrderStatus.READY`
  - `order.pickupDeadline = today.plusDays(2)` (`TODAY + 2` ngày)
  - Lưu vào MySQL.
- **Phản hồi `200 OK`:** `{ "order": <LaundryOrder đã cập nhật> }`.

---

### 5.3. Đặc tả chi tiết Mục 4.2 – Dời lịch giặt có tính phí & Lịch sử dời lịch

#### 1) `POST /api/orders/{id}/reschedule`
- **Request Body:** `{ "newWashDate": "YYYY-MM-DD" }` (chấp nhận `@RequestBody(required = false)` để nếu thiếu body vẫn chủ động kiểm tra và trả lỗi chuẩn).
- **Thứ tự kiểm tra ưu tiên (đảm bảo không xung đột mã lỗi):**
  1. Không tìm thấy đơn `id` $\rightarrow$ `404` `{ "error": "Order not found" }`.
  2. `order.status != OrderStatus.RECEIVED` $\rightarrow$ `409` `{ "error": "Only RECEIVED orders can be rescheduled" }`.
  3. Kiểm tra định dạng `newWashDate` bằng `parseStrictDate`: nếu thiếu/`null`/sai định dạng/ngày không tồn tại $\rightarrow$ `400`.
  4. `!order.washDate.isAfter(today)` (`washDate <= TODAY`, đơn có ngày giặt là hôm nay hoặc đã qua) $\rightarrow$ `409` `{ "error": "Orders with washDate today or in the past cannot be rescheduled" }`.
  5. Kiểm tra khoảng ngày dời `movedDays = ChronoUnit.DAYS.between(order.washDate, newWashDate)`:
     - Nếu `!newWashDate.isAfter(order.washDate)` (`movedDays <= 0`) $\rightarrow$ `400` `{ "error": "newWashDate must be after current washDate" }`.
     - Nếu `movedDays > 5` $\rightarrow$ `400` `{ "error": "Cannot reschedule more than 5 days at once" }`.
  6. `order.rescheduleCount >= 2` $\rightarrow$ `409` `{ "error": "Order can only be rescheduled at most 2 times" }`.
  7. Kiểm tra sức chứa ngày `newWashDate` cho `order.serviceType` (tổng `weightKg` các đơn cùng dịch vụ, cùng `newWashDate`, `status != CANCELLED`, trừ chính `order.id`):
     - Nếu `bookedKg + order.weightKg > serviceType.dailyCapacityKg` $\rightarrow$ `409` `{ "error": "Daily machine capacity exceeded on newWashDate" }` (giữ nguyên `washDate` cũ).
- **Tính phí & Lưu trữ (`@Transactional`):**
  - `fee = 6000 + (movedDays - 1) * 9000`
  - Cập nhật `order`:
    - `washDate = newWashDate`
    - `rescheduleCount = order.rescheduleCount + 1`
    - `rescheduleFee = order.rescheduleFee + fee`
  - Ghi 1 bản ghi `RescheduleLog` mới vào bảng `reschedule_logs` với `orderId`, `oldWashDate`, `newWashDate`, `movedDays`, `fee`, `rescheduledDate = today`.
- **Phản hồi `200 OK`:**
  ```json
  {
    "order": { ... },
    "fee": 24000,
    "history": [
      {
        "id": 1,
        "orderId": 5,
        "oldWashDate": "2026-12-25",
        "newWashDate": "2026-12-28",
        "movedDays": 3,
        "fee": 24000,
        "rescheduledDate": "2026-12-22"
      }
    ]
  }
  ```

#### 2) `GET /api/orders/{id}` `[Builder Call]` (Xem chi tiết đơn & lịch sử dời lịch bền vững)
- Không tìm thấy đơn `id` $\rightarrow$ `404` `{ "error": "Order not found" }`.
- Trả về `200 OK`: `{ "order": <LaundryOrder>, "history": <List<RescheduleLog> sắp xếp theo id tăng dần> }`.
- Đảm bảo khi người dùng tải lại trang (F5) rồi bấm xem lịch sử, giao diện gọi thẳng API này để đọc dữ liệu từ MySQL.

---

### 5.4. Đặc tả chi tiết Mục 4.3 – Khách lấy đồ, Quy tắc thất lạc một phần & Báo cáo theo khách

#### 1) `POST /api/orders/{id}/pickup` (Lấy đồ)
- **Request Body:**
  ```json
  {
    "paymentMethod": "CASH",
    "lostWeightKg": 0
  }
  ```
  *(Trường `lostWeightKg` là **không bắt buộc**; khi lấy đồ bình thường chỉ cần gửi `{ "paymentMethod": "CASH" }` hoặc `{ "paymentMethod": "CARD" }`).*
- **Thứ tự kiểm tra:**
  1. Không tìm thấy đơn `id` $\rightarrow$ `404` `{ "error": "Order not found" }`.
  2. `order.status != OrderStatus.READY` $\rightarrow$ `409` `{ "error": "Only READY orders can be picked up" }`.
  3. `paymentMethod` thiếu/`null`/rỗng hoặc khác `"CASH"` và `"CARD"` $\rightarrow$ `400` `{ "error": "paymentMethod is required and must be CASH or CARD" }`.
  4. Nếu `lostWeightKg != null && lostWeightKg != 0`:
     - Nếu `lostWeightKg < 0` hoặc `lostWeightKg >= order.weightKg` $\rightarrow$ `400` `{ "error": "lostWeightKg must be between 1 and weightKg - 1 for partial loss" }`.
- **Xử lý trường hợp lấy đồ bình thường (`lostWeightKg == null || lostWeightKg == 0`) (`@Transactional`):**
  - `lateDays = Math.max(0, (int) ChronoUnit.DAYS.between(order.pickupDeadline, today))`
  - `storageFee`:
    - `lateDays == 0` $\Rightarrow$ `0`
    - `lateDays >= 1` $\Rightarrow$ `Math.min(order.washFee, 6000 + (lateDays - 1) * 9000)`
  - `pointsEarned`:
    - `lateDays == 0` $\Rightarrow$ `order.washFee / 10000` (lấy phần nguyên)
    - `lateDays >= 1` $\Rightarrow$ `0`
  - Cộng điểm khách hàng: nếu `pointsEarned > 0`, cập nhật `customer.points = customer.points + pointsEarned` và lưu `customer`.
  - Cập nhật đơn: `paymentMethod`, `storageFee`, `pointsEarned`, `lostWeightKg = 0`, `compensationAmount = 0`, `pickedUpDate = today`, `status = OrderStatus.PICKED_UP`.
- **Xử lý trường hợp thất lạc một phần (`1 <= lostWeightKg < order.weightKg`):** Áp dụng theo Mục 5.5 bên dưới.
- **Phản hồi `200 OK`:** `{ "order": <LaundryOrder đã cập nhật> }` *(đối tượng `order` chứa đầy đủ `status: "PICKED_UP"`, `storageFee`, `pointsEarned`, `paymentMethod`, `pickedUpDate`, `washFee`, `lostWeightKg`, `compensationAmount`, và `customer` với `points` mới)*.

---

### 5.5. Quy Tắc Tự Quyết (Mục 4.3): Đồ Giặt Bị Thất Lạc Một Phần

1. **Câu hỏi nghiệp vụ:**
   > Khi khách đến nhận một đơn giặt đang ở trạng thái `READY` nhưng tiệm làm thất lạc một phần số kg đồ giặt của đơn (`1 <= lostWeightKg < weightKg`), hệ thống cần tính lại tiền giặt/bồi thường, phí lưu kho (nếu khách lấy trễ) và điểm thưởng của khách như thế nào?

2. **Quyết định (Phương án A):**
   - **Đầu vào:** Gửi kèm trường tuỳ chọn `lostWeightKg` (số nguyên kg bị thất lạc) vào `POST /api/orders/{id}/pickup`. Chỉ chấp nhận thất lạc một phần khi `1 <= lostWeightKg < order.weightKg`; nếu `< 0` hoặc `>= order.weightKg` (bao gồm cả đơn `1 kg` không thể thất lạc một phần theo số kg nguyên) thì trả lỗi `400`. Nếu không gửi `lostWeightKg` hoặc gửi `0` thì xử lý lấy đồ bình thường.
   - **Giảm trừ tiền giặt (Khấu trừ trực tiếp phần kg bị mất):**
     - Ghi nhận số tiền khấu trừ `compensationAmount = lostWeightKg * serviceType.pricePerKg`.
     - Giảm trực tiếp `washFee` của đơn xuống đúng phần đồ thực giao:
       `newWashFee = originalWashFee - compensationAmount = (weightKg - lostWeightKg) * serviceType.pricePerKg`.
   - **Miễn phí lưu kho:** Đặt `storageFee = 0` bất kể khách đến đúng hạn hay trễ hạn.
   - **Điểm thưởng thiện chí:** Vẫn cộng điểm thưởng cho khách tính theo **tiền giặt gốc ban đầu** (`pointsEarned = originalWashFee / 10000`, lấy phần nguyên) ngay cả khi khách lấy trễ hạn, và cộng vào `customer.points`.
   - **Lưu vết trên đơn:** Lưu `lostWeightKg`, `compensationAmount`, `washFee = newWashFee`, `storageFee = 0`, `pointsEarned`, `paymentMethod`, `pickedUpDate = TODAY`, `status = PICKED_UP`.

3. **Lý do chọn quy tắc này:**
   - **Công bằng & hợp lý thực tế:** Tiệm chỉ được thu tiền giặt trên khối lượng đồ thực tế trao trả cho khách; đồng thời khi tiệm làm mất đồ của khách thì không được phạt phí lưu kho khách và nên giữ nguyên điểm thưởng gốc như chính sách thiện chí giữ chân khách hàng.
   - **Nhất quán tuyệt đối với Báo cáo theo khách:** Công thức báo cáo của đề quy định `Tổng tiền = washFee + rescheduleFee + storageFee`. Việc cập nhật `washFee` về đúng số tiền giặt thực thu và `storageFee = 0` giúp Báo cáo theo khách phản ánh chính xác 100% số tiền thực tế tiệm thu được từ khách mà không phá vỡ công thức tổng hợp chung, đồng thời hai cột `lost_weight_kg` và `compensation_amount` vẫn giữ trọn vẹn dấu vết kiểm toán.

4. **Ca kiểm chứng (Test Case):**
   - **Dữ liệu đầu vào (trên `init.sql`, `TODAY = 2026-12-22`):**
     - Đơn `#14` của khách `#2` (`Tran Van Hung`, đang có `points = 12`), dịch vụ `BEDDING` (`pricePerKg = 30.000`), `weightKg = 6`, `washFee` gốc `= 180.000`, `status = READY`, `pickupDeadline = 2026-12-18` (khách đến lấy ngày `2026-12-22`, trễ `4` ngày).
     - Gọi `POST /api/orders/14/pickup` với body:
       `{ "paymentMethod": "CARD", "lostWeightKg": 2 }`
   - **Kết quả kỳ vọng (`200 OK`):**
     - `lostWeightKg = 2`
     - `compensationAmount = 2 * 30.000 = 60.000`
     - `washFee` mới `= 180.000 - 60.000 = 120.000`
     - `storageFee = 0` (được miễn toàn bộ `33.000` phí trễ 4 ngày)
     - `pointsEarned = 180.000 / 10.000 = 18` điểm; điểm của khách `#2` (`Tran Van Hung`) tăng từ `12` lên `30`
     - `paymentMethod = "CARD"`, `status = "PICKED_UP"`, `pickedUpDate = "2026-12-22"`
   - **Ca biên lỗi đi kèm:** Nếu gửi `lostWeightKg: 6` (`>= weightKg`) hoặc `lostWeightKg: -1` $\rightarrow$ trả `400 Bad Request`, đơn `#14` giữ nguyên trạng thái `READY`.

---

#### 2) `GET /api/reports/customers?from={YYYY-MM-DD}&to={YYYY-MM-DD}` (Báo cáo theo khách)
- **Kiểm tra hợp lệ (`400 Bad Request`):**
  - Thiếu `from` hoặc thiếu `to` (`null`/rỗng) $\rightarrow$ `400` `{ "error": "Both from and to dates are required" }`.
  - `from` hoặc `to` không phải ngày lịch hợp lệ `YYYY-MM-DD` (dùng `parseStrictDate`) $\rightarrow$ `400`.
  - `from.isAfter(to)` (`from > to`) $\rightarrow$ `400` `{ "error": "from date must not be after to date" }`.
- **Xử lý tổng hợp:**
  - Lọc các đơn có `status == OrderStatus.PICKED_UP`, `pickedUpDate != null`, `!pickedUpDate.isBefore(from)` và `!pickedUpDate.isAfter(to)` (tính cả hai ngày biên `from` và `to`).
  - Gom nhóm theo `order.customer.id`. Chỉ giữ các khách hàng có **ít nhất 1 đơn** trong kết quả lọc.
  - Với mỗi khách, tính:
    - `customerId`: mã khách
    - `customerName`: tên khách
    - `pickedUpOrderCount`: tổng số đơn đã lấy trong khoảng ngày
    - `lateOrderCount`: số đơn trong nhóm có `order.pickedUpDate.isAfter(order.pickupDeadline)` (`pickedUpDate > pickupDeadline`)
    - `totalAmount`: tổng `(order.washFee + order.rescheduleFee + order.storageFee)` của các đơn trong nhóm
  - Sắp xếp danh sách kết quả theo `customerId` **tăng dần** (không xếp hạng doanh thu).
- **Phản hồi `200 OK`:**
  ```json
  {
    "from": "2026-12-10",
    "to": "2026-12-21",
    "customers": [
      {
        "customerId": 1,
        "customerName": "Nguyen Thi Lan",
        "pickedUpOrderCount": 1,
        "lateOrderCount": 0,
        "totalAmount": 150000
      }
    ]
  }
  ```

---

## 6. Danh Sách Trường Hợp Biên Bắt Buộc Xử Lý (Edge Cases)

1. **Lọc đơn (4.1):**
   - `?status=DONE` (sai enum), `?status=received` (sai chữ hoa/thường), `?serviceType=IRON` (sai mã dịch vụ), `?washDate=2026-13-01` hoặc `2026-02-29` (ngày không có thật) $\rightarrow$ tất cả đều trả `400`, không bao giờ trả `500`.
   - Truyền chuỗi rỗng `?status=&serviceType=&washDate=` $\rightarrow$ trả toàn bộ danh sách đơn `200`.
2. **Giặt xong (4.1):**
   - Đơn có `washDate == TODAY` (biên bằng, VD đơn `#1` ngày `2026-12-22`) $\rightarrow$ **cho phép** giặt xong (`200`), `pickupDeadline = 2026-12-24`.
   - Đơn có `washDate < TODAY` (VD đơn `#3` ngày `2026-12-21`) $\rightarrow$ `pickupDeadline` vẫn tính theo **`TODAY + 2`** (`2026-12-24`), không tính theo `washDate + 2`.
3. **Dời lịch (4.2):**
   - Đơn có `washDate == TODAY` (biên bằng, VD đơn `#1`) $\rightarrow$ **chặn `409`** (khác với Giặt xong!).
   - Dời đúng `1` ngày (`movedDays == 1` $\rightarrow$ phí `6.000`) và đúng `5` ngày (`movedDays == 5` $\rightarrow$ phí `42.000`) $\rightarrow$ `200`.
   - Dời `0` ngày (`newWashDate == washDate`), lùi ngày (`newWashDate < washDate`), hoặc `6` ngày (`movedDays == 6`) $\rightarrow$ `400`.
   - Đơn đã dời `1` lần từ `init.sql` (VD `#16` có `reschedule_count = 1, reschedule_fee = 6000`), dời lần 2 thêm 2 ngày (`fee = 15000`) $\rightarrow$ `rescheduleCount = 2`, `rescheduleFee = 21000`, `response.fee = 15000`.
   - Đơn đã dời `2` lần từ `init.sql` (VD `#6` có `reschedule_count = 2` dù bảng `reschedule_logs` chưa có dòng nào) $\rightarrow$ dời tiếp bị **chặn `409`**.
   - Tổng số kg ngày mới sau khi dời **bằng đúng** `dailyCapacityKg` (VD `27 + 3 = 30 / 30 kg`) $\rightarrow$ **hợp lệ `200`**.
   - Ngày mới có đơn `CANCELLED` (VD ngày `2026-12-25` đơn `#10` `5 kg` `CANCELLED`) $\rightarrow$ không cộng `5 kg` đó vào sức chứa đã dùng.
4. **Lấy đồ & Báo cáo (4.3):**
   - Khách lấy **đúng ngày hạn** (`TODAY == pickupDeadline`, VD đơn `#12` hạn `2026-12-22`) $\rightarrow$ `lateDays = 0`, `storageFee = 0`, vẫn được cộng đủ điểm thưởng.
   - Khách lấy **trễ đúng 1 ngày** (`lateDays == 1`) $\rightarrow$ `storageFee = min(washFee, 6000)`, `pointsEarned = 0`.
   - Phí lưu kho vượt tiền giặt (VD đơn `#15` `washFee = 40.000`, trễ 7 ngày phí gốc `60.000`) $\rightarrow$ chạm trần `storageFee = 40.000`.
   - Tiền giặt lẻ hàng nghìn (VD `135.000`) khi lấy đúng hạn $\rightarrow$ điểm thưởng lấy phần nguyên `13` (không làm tròn lên `14`).
   - Đơn đã `PICKED_UP` gọi lại `/ready`, `/reschedule`, hoặc `/pickup` $\rightarrow$ đều bị chặn `409`.
   - Báo cáo có `from == to` $\rightarrow$ hợp lệ `200` (lọc đúng 1 ngày đó). Khoảng ngày hợp lệ nhưng không có đơn `PICKED_UP` nào $\rightarrow$ trả `200` với mảng `customers: []`.

---

## 7. Thiết Kế Giao Diện React (`frontend/`)

Giữ bố cục thẻ `.card` trực quan của `App.jsx` và bổ sung:
1. **Thanh thông tin & Danh sách khách hàng `[Builder Call]`:** Hiển thị điểm thưởng hiện tại của khách ngay trong ô chọn khách khi tạo đơn (VD `Nguyen Thi Lan (40 điểm)`) và làm mới lại danh sách khách sau mỗi lần lấy đồ để thấy ngay điểm thưởng vừa cộng.
2. **Bộ lọc đơn (`filter-row`):**
   - Ô chọn Trạng thái (có sẵn).
   - Ô chọn Dịch vụ mới (`Tất cả dịch vụ`, `Wash and Fold`, `Dry Clean`, `Bedding`).
   - Ô chọn Ngày giặt (có sẵn) + nút `Xoá lọc` `[Builder Call]` tiện thao tác.
3. **Bảng danh sách đơn & Thao tác từng dòng:**
   - Hiển thị rõ: `ID`, `Khách`, `Dịch vụ`, `Số kg`, `Ngày giặt`, `Tiền giặt`, `Phí dời / Lưu kho`, `Hạn lấy / Ngày lấy`, `Trạng thái`, và cột `Thao tác`.
   - Cột `Thao tác` cho từng đơn:
     - Nút **Giặt xong** (gọi `POST /api/orders/{id}/ready`).
     - Nút **Dời lịch** (mở khung chọn `newWashDate` và xác nhận gọi `POST /api/orders/{id}/reschedule`).
     - Nút **Lịch sử** (gọi `GET /api/orders/{id}` từ MySQL và hiển thị bảng lịch sử dời lịch của đơn đó – đảm bảo F5 tải lại trang vẫn xem được nguyên vẹn).
     - Nút **Lấy đồ** (mở khung chọn `CASH` / `CARD` và ô nhập tuỳ chọn `Số kg thất lạc (nếu có)`, xác nhận gọi `POST /api/orders/{id}/pickup`).
4. **Thẻ Báo cáo theo khách (cuối trang):**
   - Hai ô chọn ngày `Từ ngày (from)` và `Đến ngày (to)` + nút **Xem báo cáo**.
   - Bảng hiển thị: `Mã khách`, `Tên khách`, `Số đơn đã lấy`, `Số đơn lấy trễ`, `Tổng tiền (VND)`.

---

## 8. Phần Để Lại Cho Người Triển Khai (What's Left to the Builder)

- Chi tiết thông điệp tiếng Anh trong `{ "error": "..." }` (miễn rõ nghĩa và đúng mã HTTP `400`/`404`/`409`).
- Tinh chỉnh CSS phụ trợ trong `styles.css` cho khung thao tác Dời lịch / Lịch sử / Lấy đồ và bảng Báo cáo sao cho gọn, không vỡ bố cục trên màn hình desktop và không phát sinh bất kỳ lỗi/cảnh báo đỏ nào trên Console trình duyệt.
- Cấu trúc các lớp DTO request/response trong package `com.laundrygo.dto`.
