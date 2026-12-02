# Cơ sở dữ liệu PostgreSQL – Nhà hàng Thanh Tính

Thư mục này chứa migration SQL theo phiên bản và script seed dữ liệu giả (E.2, E.4, E.5).

## Cấu trúc

- `migrations/V001__init_schema.sql`: Toàn bộ 12 bảng nghiệp vụ, khóa chính/ngoại và `CHECK` constraint.
- `migrations/V002__indexes_and_guards.sql`: Chỉ mục tra bàn trống, tra mã đặt bàn, doanh thu và unique index chống hai đơn mở cùng lúc trên một bàn.
- `seed/dev_seed.sql`: Dữ liệu giả cơ bản (vai trò, tài khoản thử, 16 bàn, 24 món) dùng khi chạy thủ công bằng `psql`. Lưu ý: backend Spring Boot cũng tự động nạp đầy đủ dữ liệu giả 30 ngày khi bật profile `dev`.

## Chạy thủ công bằng `psql`

```powershell
$env:PGPASSWORD='123456'
$psql = 'D:\Program Files\PostgreSQL\18\bin\psql.exe'
& $psql -h 127.0.0.1 -p 5432 -U postgres -c "CREATE DATABASE thanhtinh_dev ENCODING 'UTF8';"
& $psql -h 127.0.0.1 -p 5432 -U postgres -d thanhtinh_dev -f database/migrations/V001__init_schema.sql
& $psql -h 127.0.0.1 -p 5432 -U postgres -d thanhtinh_dev -f database/migrations/V002__indexes_and_guards.sql
& $psql -h 127.0.0.1 -p 5432 -U postgres -d thanhtinh_dev -f database/seed/dev_seed.sql
```

## Sao lưu & khôi phục (`pg_dump` / `pg_restore` – Q.3)

```powershell
& 'D:\Program Files\PostgreSQL\18\bin\pg_dump.exe' -h 127.0.0.1 -p 5432 -U postgres -Fc -d thanhtinh_dev -f backup_thanhtinh.dump
& 'D:\Program Files\PostgreSQL\18\bin\pg_restore.exe' -h 127.0.0.1 -p 5432 -U postgres -d thanhtinh_restore -c --if-exists backup_thanhtinh.dump
```
