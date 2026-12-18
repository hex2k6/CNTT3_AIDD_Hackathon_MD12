# Quy Ước Dự Án Cho AI Agent (AGENTS.md) – LaundryGo Orders

Tệp này quy định các ràng buộc kỹ thuật, quy chuẩn mã nguồn, kiến trúc dữ liệu và quy trình kiểm chứng bắt buộc cho AI Agent khi làm việc trên dự án `laundrygo-orders` (Đề 12 – AIDD Hackathon 01). Mọi quy tắc đều có cách kiểm chứng cụ thể.

---

## 1. Kiến Trúc & Ranh Giới Tệp Tin (Scope & File Boundaries)

### 1.1. Cấu trúc thư mục được phép chỉnh sửa / thêm mới
- `AGENTS.md`, `.gitignore`, `docs/superpowers/specs/*.md`, `docs/superpowers/plans/*.md`: Tài liệu quy ước, đặc tả và kế hoạch.
- `laundrygo-orders/backend/src/main/java/com/laundrygo/**`: Mã nguồn Backend Java 17 + Spring Boot 3.
- `laundrygo-orders/backend/src/test/java/com/laundrygo/**`: Kiểm thử tự động JUnit / MockMvc.
- `laundrygo-orders/frontend/src/**`: Mã nguồn giao diện React + Vite (`App.jsx`, `api/ordersApi.js`, `styles.css`).
- `submission.md`: Phiếu nộp bài ghi bằng chứng chạy thật và phản biện mã.

### 1.2. Các tệp CẤM sửa hoặc CẤM đưa lên Git
1. **CẤM sửa `sample-agent.diff`**: Tệp đề phát kèm dùng cho mục 4.4.
   - *Cách kiểm chứng:* `git diff a00019e -- sample-agent.diff` phải rỗng (`0` dòng thay đổi).
2. **CẤM sửa `laundrygo-orders/database/init.sql` và `laundrygo-orders/backend/src/main/resources/application.properties` (giá trị `laundrygo.today`)**: Backend bắt buộc khởi động và chạy đúng trên `init.sql` gốc cũng như bộ dữ liệu chấm ẩn của giảng viên.
   - *Cách kiểm chứng:* `git diff a00019e -- laundrygo-orders/database/init.sql` phải rỗng.
3. **CẤM sửa giá trị `LAUNDRYGO_TODAY=2026-12-22` trong `laundrygo-orders/.env`**.
   - *Cách kiểm chứng:* `GET http://localhost:8080/api/health` trả về `{"ok":true,"today":"2026-12-22"}`.
4. **CẤM commit bí mật và thư mục sinh tự động**: `.env`, `backend/build/`, `backend/.gradle/`, `backend/bin/`, `frontend/node_modules/`, `frontend/dist/`, `*.pdf`.
   - *Cách kiểm chứng:* `git status` báo `working tree clean` và `git ls-files` không chứa bất kỳ đường dẫn nào ở trên.

---

## 2. Quy Chuẩn Đặt Tên, Kiểu Dữ Liệu & Chống Hardcode

1. **Ngôn ngữ định danh**: Mọi tên tệp, lớp (`PascalCase`), biến/hàm/JSON field (`camelCase`), bảng/cột MySQL (`snake_case`), hằng số/enum (`UPPER_SNAKE_CASE`) mới **bắt buộc đặt bằng tiếng Anh có nghĩa**. Nhãn hiển thị giao diện người dùng (UI) dùng tiếng Việt đồng nhất với `App.jsx` hiện có.
   - *Cách kiểm chứng:* Duyệt `git diff` toàn bộ `backend/` và `frontend/`.
2. **Tiền tệ và điểm thưởng**: Bắt buộc dùng số nguyên (`int` / `Integer` trong Java, `INT` trong MySQL). Không dùng `double`, `float` hay làm tròn số thực; phép tính điểm chia `10000` dùng phép chia nguyên dương (`washFee / 10000`).
   - *Cách kiểm chứng:* Kiểm tra kiểu dữ liệu trong Entity/DTO/Service và test đơn giá lẻ (VD `135000 -> 13` điểm).
3. **CẤM Hardcode dữ liệu mẫu**:
   - Không viết cứng ngày `2026-12-22` trong logic nghiệp vụ; luôn lấy qua `orderService.getToday()`.
   - Không viết cứng giá tiền (`20000`, `45000`, `30000`) hay sức chứa (`30`, `12`, `20`); luôn đọc từ `order.getServiceType().getPricePerKg()` và `getDailyCapacityKg()` trong CSDL.
   - Không viết cứng `id` đơn hàng hoặc `id` khách hàng.
   - *Cách kiểm chứng:* Tìm kiếm chuỗi cứng trong `backend/src/main` và chạy bộ kiểm thử với đơn giá/sức chứa/ngày giả lập khác `init.sql`.
4. **Tương thích Schema tự động (`spring.jpa.hibernate.ddl-auto=update`)**:
   - Mọi cột mới thêm vào bảng `laundry_orders` (`payment_method`, `lost_weight_kg`, `compensation_amount`) **phải cho phép `NULL` ở tầng CSDL (`@Column(..., nullable = true)`)** để Hibernate `ALTER TABLE` thành công trên 22 bản ghi có sẵn mỗi khi nạp lại `init.sql` gốc mà không phát sinh lỗi khởi động.
   - Bảng lịch sử dời lịch (`reschedule_logs`) khai báo bằng JPA `@Entity` để Hibernate tự tạo bảng khi Backend khởi động sau mỗi lần chạy `init.sql`.
   - *Cách kiểm chứng:* Dừng Backend $\rightarrow$ nạp lại `database/init.sql` gốc $\rightarrow$ chạy `.\gradlew.bat bootRun` khởi động thành công không có lỗi SQL.

---

## 3. Hợp Đồng API, Mã Lỗi HTTP & Toàn Vẹn Giao Dịch

1. **Định dạng lỗi thống nhất**: Mọi phản hồi lỗi đều trả JSON dạng `{ "error": "<mô tả lỗi>" }` thông qua `ApiException` và `GlobalExceptionHandler` (bao gồm cả lỗi sai kiểu `@PathVariable`, JSON hỏng `HttpMessageNotReadableException`, hoặc thiếu query param). Không bao giờ để lọt lỗi `500 Internal Server Error` cho đầu vào sai của người dùng.
2. **Phân định mã trạng thái HTTP**:
   - `400 Bad Request`: Tham số thiếu/rỗng, sai kiểu, sai enum (`status`, `serviceType`, `paymentMethod`), sai định dạng ngày `YYYY-MM-DD` hoặc ngày không có thật trên lịch (`2026-13-01`, `2026-02-29`), sai khoảng ngày (`from > to`, `newWashDate <= washDate`, `movedDays > 5`, `lostWeightKg < 0` hoặc `lostWeightKg >= weightKg`).
   - `404 Not Found`: Không tìm thấy đơn hàng (`orderId`), khách hàng (`customerId`) hoặc loại dịch vụ.
   - `409 Conflict`: Vi phạm trạng thái đơn hiện tại, chưa tới ngày giặt (khi giặt xong), đã tới/qua ngày giặt (khi dời lịch), vượt số lần dời tối đa (`>= 2`), vượt sức chứa máy trong ngày.
3. **Thứ tự ưu tiên kiểm tra lỗi**:
   - Luôn kiểm tra sự tồn tại của đơn (`404`) **trước tiên**.
   - Tiếp theo kiểm tra trạng thái đơn hợp lệ (`409`) **trước** các phép so sánh khoảng cách ngày với đơn nhằm tránh đơn cũ ở trạng thái `READY`/`PICKED_UP`/`CANCELLED` bị báo nhầm mã `400`.
4. **Tính nguyên tử (`@Transactional`)**: Các thao tác ghi nhiều bảng (`rescheduleOrder` cập nhật `laundry_orders` + ghi `reschedule_logs`; `pickupOrder` cập nhật `laundry_orders` + cộng điểm `customers`) bắt buộc đặt trong `@Transactional`.

---

## 4. Quy Trình Giao Việc Theo Bước Nhỏ & Kiểm Chứng Bắt Buộc

1. **Không làm hỏng chức năng có sẵn**: `GET /api/health`, `GET /api/service-types`, `GET /api/customers`, `GET /api/orders`, `POST /api/orders` và giao diện tạo đơn/lọc đơn phải tiếp tục hoạt động đúng như ban đầu.
2. **Kiểm chứng sau mỗi bước triển khai**:
   - Chạy kiểm thử Backend: `cd laundrygo-orders/backend; .\gradlew.bat test` (phải `BUILD SUCCESSFUL`).
   - Chạy build Frontend: `cd laundrygo-orders/frontend; npm run build` (phải thành công, không lỗi cú pháp/import).
   - Chạy kiểm chứng thực tế trên MySQL + Backend cổng `8080` + Frontend cổng `5173` cho cả ca thành công và ca lỗi trước khi sang bước kế tiếp.
3. **Quy tắc Git theo tiến độ**:
   - Commit đầu tiên (`a00019e`) giữ nguyên `starter-kit` chưa sửa.
   - Thực hiện tối thiểu 3 commit rõ ràng theo từng chặng (`docs` $\rightarrow$ `feat 4.1` $\rightarrow$ `feat 4.2` $\rightarrow$ `feat 4.3` $\rightarrow$ `docs submission`).
   - Kiểm tra `git diff --stat a00019e HEAD` và `git status` sạch trước mỗi lần commit.
