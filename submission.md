# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 12
- **Họ và tên:** Bui Van Phuong
- **Lớp:** CNTT3
- **Link repository GitHub:** https://github.com/hex2k6/CNTT3_AIDD_Hackathon_MD12.git
- **Hệ điều hành:** Windows
- **Phiên bản Java:** OpenJDK 17.0.20.1 (Temurin, build 17.0.20.1+1)
- **Phiên bản Node.js:** v22.18.0
- **Phiên bản npm:** 11.5.2

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

- Quy ước dự án: [`AGENTS.md`](./AGENTS.md)
- Đặc tả thiết kế: [`docs/superpowers/specs/2026-12-18-laundrygo-orders-design.md`](./docs/superpowers/specs/2026-12-18-laundrygo-orders-design.md)
- Kế hoạch triển khai: [`docs/superpowers/plans/2026-12-18-laundrygo-orders.md`](./docs/superpowers/plans/2026-12-18-laundrygo-orders.md)

Quyết định về đồ giặt thất lạc một phần được ghi trong đặc tả, **Mục 5.5 – Phương án A**: chỉ chấp nhận `1 <= lostWeightKg < weightKg`; khấu trừ `lostWeightKg * pricePerKg` khỏi `washFee`, miễn phí lưu kho và vẫn cộng điểm theo `originalWashFee / 10000`. Trường hợp cân nặng thất lạc âm hoặc bằng/vượt tổng cân nặng trả `400 Bad Request`.

## 2. Bằng chứng chạy thật – mục 4.1 (Lọc đơn, lọc theo dịch vụ, giặt xong)

Backend chạy trong Docker với MySQL 8 dùng bản `init.sql` gốc trên database kiểm thử cô lập; API có base URL `http://localhost:8081`. Container kiểm thử đã được dọn sau khi xác minh; database Docker ở cổng `8080/3306` không bị thay đổi.

| Thao tác HTTP | Kết quả thực tế |
|---|---|
| `GET /api/orders?status=RECEIVED&serviceType=WASH_FOLD&washDate=2026-12-27` | `200 OK`, danh sách ID `8, 9`, sắp xếp tăng dần. |
| `GET /api/orders?status=DONE` | `400`, `{"error":"Invalid status filter"}`. |
| `GET /api/orders?serviceType=IRON` | `400`, `{"error":"Invalid serviceType filter"}`. |
| `GET /api/orders?washDate=2026-02-29` | `400`, `{"error":"washDate is not a valid calendar date"}`. |
| `POST /api/orders/3/ready` | `200`, `status=READY`, `pickupDeadline=2026-12-24` (ngày giặt `2026-12-21`). |
| `POST /api/orders/2/ready` | `409`, `{"error":"Order cannot be marked ready before its wash date"}`. |
| `POST /api/orders/999/ready` | `404`, `{"error":"Order not found"}`. |
| `POST /api/orders/abc/ready` | `400`, `{"error":"Invalid value for parameter id"}`. |

`OrderFeature41Test` cũng xác minh ngày giặt bằng hôm nay `2026-12-22` đặt hạn lấy `2026-12-24`, cùng các trạng thái sai/đơn không tồn tại.

## 3. Bằng chứng chạy thật – mục 4.2 (Dời lịch và lịch sử)

| Thao tác HTTP | Kết quả thực tế |
|---|---|
| `POST /api/orders/4/reschedule` với `{"newWashDate":"2026-12-25"}` | `200`, ngày giặt mới `2026-12-25`, phí `15000`, lịch sử có 1 dòng. |
| `POST /api/orders/7/reschedule` với `{"newWashDate":"2026-12-29"}` | `200`, phí dời 3 ngày `24000`, lịch sử có 1 dòng. |
| `POST /api/orders/5/reschedule` với `{"newWashDate":"2026-12-27"}` | `409`, vượt sức chứa; ngày cũ được giữ nguyên. |
| `POST /api/orders/6/reschedule` với `{"newWashDate":"2026-12-28"}` | `409`, đã đạt giới hạn 2 lần dời. |
| `POST /api/orders/2/reschedule` với ngày `2026-13-01` | `400`, ngày lịch không hợp lệ. |
| `POST /api/orders/1/reschedule` với ngày mới `2026-12-25` | `409`, ngày giặt cũ là hôm nay. |
| `POST /api/orders/10/reschedule` với ngày mới `2026-12-27` | `409`, đơn đã huỷ/không ở trạng thái `RECEIVED`. |
| `GET /api/orders/4` sau khi dời lịch | `200`, MySQL trả lịch sử đã lưu: ngày thực hiện `2026-12-22`, phí `15000`. |

`OrderFeature42Test` kiểm tra thêm giới hạn dời tối đa 5 ngày, thứ tự ưu tiên lỗi `404` → `409` trạng thái → `400` ngày/khoảng → `409` giới hạn/sức chứa, và sức chứa động.

## 4. Bằng chứng chạy thật – mục 4.3 (Lấy đồ và báo cáo)

| Thao tác HTTP | Kết quả thực tế |
|---|---|
| `POST /api/orders/12/pickup` với `{"paymentMethod":"CASH"}` | `200`, đúng hạn: phí lưu kho `0`, điểm `14`, điểm khách tăng `60 → 74`. |
| `POST /api/orders/13/pickup` với `{"paymentMethod":"CARD"}` | `200`, trễ 2 ngày: phí lưu kho `15000`, điểm `0`. |
| `POST /api/orders/15/pickup` với `{"paymentMethod":"CASH"}` | `200`, trễ 7 ngày: phí lưu kho chạm trần `40000` (bằng `washFee`), điểm `0`. |
| `POST /api/orders/14/pickup` với `{"paymentMethod":"CARD","lostWeightKg":2}` | `200`, trễ 4 ngày nhưng miễn phí lưu kho; bồi thường `60000`, `washFee` còn `120000`, điểm thiện chí `18`, điểm khách tăng `12 → 30`. |
| `POST /api/orders/12/pickup` thử `lostWeightKg=-1` hoặc `lostWeightKg=7` (bằng tổng cân nặng) trước khi nhận đồ | Cả hai trả `400`; đơn không bị thay đổi bởi request lỗi. |
| `POST /api/orders/2/pickup` với `{"paymentMethod":"CASH"}` | `409`, đơn chưa ở trạng thái `READY`. |
| `GET /api/reports/customers?from=2026-12-10&to=2026-12-21` | `200`: khách `1: (1 đơn, 0 trễ, 150000)`, `2: (1, 1, 81000)`, `5: (2, 0, 270000)`, `6: (1, 1, 213000)`. |
| `GET /api/reports/customers?from=2026-12-25&to=2026-12-10` | `400`, `{"error":"from date must not be after to date"}`. |
| `GET /api/reports/customers?from=2026-04-31&to=2026-12-21` | `400`, ngày lịch không hợp lệ. |

Sau khi Backend khởi động, kiểm tra MySQL xác nhận Hibernate tạo bảng `reschedule_logs` (`COUNT(*)` trong `information_schema.tables` bằng `1`). `OrderFeature43Test` có 6 test, gồm thiếu/sai `paymentMethod`, trạng thái không hợp lệ, số kg thất lạc không phải số nguyên, report một ngày/khoảng rỗng và ngày không tồn tại.

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `markReady`: `ChronoUnit.DAYS.between(order.getWashDate(), today)` rồi chỉ từ chối khi `daysUntilWash > 0`. | So sánh ngày bị đảo. Đơn `#2` có `washDate=2026-12-24`, trong khi `TODAY=2026-12-22`; phép tính cho số âm nên không bị từ chối và đơn tương lai có thể chuyển sang `READY`. | Kiểm tra `order.getWashDate().isAfter(today)` và trả `409`; sau đó mới đổi trạng thái và đặt `pickupDeadline=today.plusDays(2)`. |
| 2 | `rescheduleOrder`: không kiểm tra `order.getStatus() == RECEIVED` sau khi tìm đơn; kiểm tra khoảng ngày dời trước điều kiện ngày đã qua. | Đơn `#14` đang `READY`, ngày giặt `2026-12-16`; yêu cầu dời sang `2026-12-25` bị trả nhầm `400` vì hơn 5 ngày, thay vì `409` do trạng thái không hợp lệ. Đơn `#10` `CANCELLED` cũng không được chặn rõ theo trạng thái. | Tìm đơn trước (không có trả `404`), rồi xác thực `status == RECEIVED` (không hợp lệ trả `409`) trước khi parse/so sánh ngày và giới hạn. |
| 3 | Tính phí: `LOW_DAILY_HOLDING_FEE * movedDays`, sau đó cộng thêm `HIGH_DAILY_HOLDING_FEE * (movedDays - 1)`. | Đếm lặp phí ngày đầu. Dời 2 ngày bị tính `21000` thay vì `15000`; dời 3 ngày bị tính `36000` thay vì `24000`. | Dùng `days <= 0 ? 0 : 6000 + (days - 1) * 9000` (triển khai trong `calculateHoldingFee`). |

## 6. Git, phạm vi sửa và build (mục 4.5)

### Git history và diff trước commit phiếu nộp này

```text
01960ff fix: reject non-integer weight inputs and harden pickup form validation
83212ff feat(frontend): add service filter, ready, reschedule history, pickup and customer report UI
34946f6 feat(pickup-report): add order pickup, partial loss handling, and customer report
4aef2a6 feat(reschedule): add paid order rescheduling and MySQL reschedule history
6c87b75 feat(orders): fix filter validation, add serviceType filter and mark ready
3bcb6a4 docs: add project conventions, design spec, and implementation plan
a00019e chore: initial unmodified starter-kit

 .gitignore                                         |  12 +
 AGENTS.md                                          |  70 +++
 .../plans/2026-12-18-laundrygo-orders.md           | 307 +++++++++++++
 .../specs/2026-12-18-laundrygo-orders-design.md    | 325 ++++++++++++++
 laundrygo-orders/backend/build.gradle              |   1 +
 .../com/laundrygo/controller/OrderController.java  |  30 +-
 .../com/laundrygo/controller/ReportController.java |  25 ++
 .../java/com/laundrygo/dto/CreateOrderRequest.java |   4 +
 .../java/com/laundrygo/dto/CustomerReportItem.java |  24 +
 .../java/com/laundrygo/dto/PickupOrderRequest.java |  16 +
 .../com/laundrygo/dto/RescheduleOrderRequest.java  |   8 +
 .../laundrygo/dto/StrictIntegerDeserializer.java   |  21 +
 .../exception/GlobalExceptionHandler.java          |  14 +
 .../java/com/laundrygo/model/LaundryOrder.java     |  19 +
 .../java/com/laundrygo/model/PaymentMethod.java    |   6 +
 .../java/com/laundrygo/model/RescheduleLog.java    |  51 +++
 .../repository/RescheduleLogRepository.java        |   9 +
 .../java/com/laundrygo/service/OrderService.java   | 233 +++++++++-
 .../java/com/laundrygo/OrderFeature41Test.java     | 164 +++++++
 .../java/com/laundrygo/OrderFeature42Test.java     | 261 +++++++++++
 .../java/com/laundrygo/OrderFeature43Test.java     | 348 +++++++++++++++
 laundrygo-orders/frontend/src/App.jsx              | 482 +++++++++++++++++++--
 laundrygo-orders/frontend/src/api/ordersApi.js     |  29 +-
 laundrygo-orders/frontend/src/styles.css           |  64 ++-
 24 files changed, 2483 insertions(+), 40 deletions(-)
```

### `npm run build` tại `laundrygo-orders/frontend`

```text
> laundrygo-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-Dje7w4Km.css    2.14 kB │ gzip:  0.84 kB
dist/assets/index-CFgfYyaB.js   155.91 kB │ gzip: 49.71 kB
✓ built in 598ms
```

### Kiểm tra backend và phạm vi

- `.\gradlew.bat test --rerun-tasks` trong `laundrygo-orders/backend`: `BUILD SUCCESSFUL`; 14 tests, 0 failures, 0 errors, 0 skipped (4 test ở 4.1, 4 test ở 4.2, 6 test ở 4.3).
- `git diff a00019e -- sample-agent.diff laundrygo-orders/database/init.sql`: không có dòng thay đổi.
- `git ls-files` không chứa `.env`, thư mục build/`.gradle`/`bin`/`node_modules`/`dist` hoặc PDF.
- Các thay đổi đã commit nằm trong `.gitignore`, tài liệu, mã/test backend và mã frontend. Có một thay đổi ngoài các thư mục mã được liệt kê trong `AGENTS.md`: `laundrygo-orders/backend/build.gradle` thêm `testRuntimeOnly 'org.junit.platform:junit-platform-launcher'`; thay đổi này được ghi nhận trong diff để rà soát phạm vi.
- Thông tin thí sinh và phiếu nộp đã được cập nhật local. Trạng thái working tree cần được kiểm tra sau commit; không ghi nhận `working tree clean` trước khi commit.
