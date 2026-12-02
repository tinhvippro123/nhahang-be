# Backend Java Spring Boot 4 + PostgreSQL – Nhà hàng Thanh Tính

Backend REST API cho đồ án **Quản lý dự án phát triển phần mềm quản lý nhà hàng và đặt bàn trực tuyến** (Lê Thanh Tính – 12_ĐH_CNPM3), triển khai theo kế hoạch V4.

## Công nghệ

- **Java 21**, **Gradle 9.7.1**, **Spring Boot 4.0.8** (`webmvc`, `data-jpa`, `security`, `validation`)
- **PostgreSQL 18** (`thanhtinh_dev` cho dev, `thanhtinh_test` cho kiểm thử tích hợp)
- **JWT (JJWT 0.12.6)** kết hợp bảng `user_sessions` (hỗ trợ đăng xuất / thu hồi token ngay lập tức) và **BCrypt**

## Cấu trúc & Đối chiếu mã việc Jira (V4)

| Nhóm việc | Thành phần đã triển khai | Ghi chú |
|---|---|---|
| **E.1, G.3** | `RestaurantApplication`, `config/`, `exception/`, `controller/HealthController` | Phân lớp controller/service/repository/DTO, traceId, chuẩn lỗi HTTP 400/401/403/404/409/422/500 |
| **E.2, E.4** | `database/migrations/V001__init_schema.sql`, `V002__indexes_and_guards.sql`, `SqlMigrationRunner` | 12 bảng, CHECK/FK/index, tự động chạy migration có phiên bản & SHA-256 checksum trước Hibernate `validate` |
| **E.5** | `database/seed/dev_seed.sql`, `service/DevDataSeeder`, `controller/DevController` | Dữ liệu giả 30 ngày cho môi trường `dev` (không dùng mật khẩu rõ, tách khỏi môi trường vận hành) |
| **H.1, H.2, H.5** | `security/*`, `AuthService`, `AuthController` | `POST /api/auth/login`, `GET /api/auth/me`, `POST /api/auth/logout`, kiểm tra role `ADMIN`/`STAFF` tại từng API |
| **I.1, I.2** | `TableService`, `TableController`, `MenuService`, `MenuController` | CRUD bàn/món, kiểm tra ràng buộc khi ngừng hoạt động hoặc giảm sức chứa |
| **J.2–J.11** | `ReservationService`, `AvailabilityController`, `ReservationController` | `GET /api/tables/availability`, `SELECT ... FOR UPDATE` chống đặt trùng, tra cứu `code + phone`, xác nhận/nhận bàn/hủy/hết hạn tự động |
| **K.1, K.3, K.5** | `OrderService`, `OrderController`, `InvoiceService`, `InvoiceController` | Chụp `unit_price_snapshot`, tính tiền & VAT 8% phía server, thanh toán nội bộ idempotent theo `idempotencyKey` |
| **L.1** | `ReportService`, `ReportController` | `GET /api/reports/dashboard`, `GET /api/reports/summary` (doanh thu chỉ tính hóa đơn `PAID`) |
| **H.4, I.4, J.5, K.4, N.1–N.3** | `src/test/java/vn/thanhtinh/restaurant/*` | JUnit 5 chạy trực tiếp trên PostgreSQL thật (`thanhtinh_test`), có test tranh chấp 10 luồng đặt bàn và 8 luồng thanh toán |

## Chạy cục bộ

1. Sao chép `src/main/resources/application-local.yml.example` thành `src/main/resources/application-local.yml` (được `.gitignore` bỏ qua) và điền `password` PostgreSQL + `app.jwt.secret`, hoặc truyền biến môi trường `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`.
2. Chạy toàn bộ test tích hợp trên `thanhtinh_test`:
   ```powershell
   $env:JAVA_HOME='D:\Program Files\Java\jdk-21.0.12.1'
   cd backend
   .\gradlew.bat test --offline
   ```
3. Khởi chạy backend ở cổng `8080`:
   ```powershell
   .\gradlew.bat bootRun --offline
   ```
4. Đóng gói file JAR chạy độc lập:
   ```powershell
   .\gradlew.bat bootJar --offline
   ```
