# API đăng ký, đăng nhập (nhánh feature/a-11-dang-ky-dang-nhap)

Hợp nhất sau a-07 (AuditLog) và a-10 (SecurityConfig). Cần chạy migration V18.

| Method | Đường dẫn | Quyền | Mô tả |
|---|---|---|---|
| POST | /api/auth/register | công khai | Đăng ký, tạo tài khoản STAFF trạng thái PENDING. Mật khẩu ≥ 10 ký tự, có chữ và số. 201 / 400 / 409 |
| POST | /api/auth/login | công khai | Đăng nhập, cấp cookie phiên. 200 / 401 sai thông tin / 403 chưa kích hoạt / 423 đang bị khóa |
| GET | /api/auth/me | đã đăng nhập | Tên đăng nhập và vai |
| POST | /api/auth/password | đã đăng nhập | Đổi mật khẩu (cần mật khẩu cũ) |
| GET | /api/auth/pending | MANAGER | Danh sách tài khoản chờ duyệt |
| POST | /api/auth/users/{id}/approve, /reject | MANAGER | Duyệt hoặc từ chối; 409 nếu đã quyết định |

Quy tắc: sai mật khẩu 5 lần khóa 15 phút; mật khẩu băm bằng bộ mã hóa mặc định của Spring Security (bcrypt); đăng ký, đăng nhập, đăng nhập sai, duyệt, đổi mật khẩu đều ghi vào audit_log. Tài khoản `admin` (MANAGER) và `staff` (STAFF) được tạo khi khởi động từ `APP_ADMIN_PASSWORD`, `APP_STAFF_PASSWORD`.

```bash
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"username":"nhanvien1","password":"MatKhau12345","fullName":"Nguyễn Văn A"}'
curl -s -c cj -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"<APP_ADMIN_PASSWORD>"}'
curl -s -b cj localhost:8080/api/auth/me
curl -s -b cj localhost:8080/api/auth/pending
# duyệt: POST /api/auth/users/{id}/approve cần header X-XSRF-TOKEN (lấy từ cookie XSRF-TOKEN)
```
