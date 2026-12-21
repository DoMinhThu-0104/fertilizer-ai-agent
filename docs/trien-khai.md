# Triển khai (Neon + Render + Vercel)

Tài liệu này chỉ ghi **tên** biến môi trường. Giá trị đặt trực tiếp trên từng nền tảng, không ghi vào Git, nhật ký hay tin nhắn.
Ba thành phần: cơ sở dữ liệu PostgreSQL trên **Neon**, backend Spring Boot trên **Render** (chạy bằng Docker), web Next.js trên **Vercel**.
Kiểm tra lại điều kiện và giới hạn hiện tại của gói miễn phí trên trang của từng nền tảng trước khi chọn.

## 1. Neon (PostgreSQL)

Tạo dự án và cơ sở dữ liệu, lấy thông tin kết nối rồi đặt vào backend (xem mục 2). Flyway tự tạo bảng khi backend khởi động lần đầu.

| Biến (đặt ở Render) | Ý nghĩa |
|---|---|
| `POSTGRES_HOST` | Tên máy chủ Postgres do Neon cấp |
| `POSTGRES_PORT` | `5432` |
| `POSTGRES_DB` | Tên cơ sở dữ liệu |
| `POSTGRES_USER` | Tên người dùng cơ sở dữ liệu |
| `POSTGRES_PASSWORD` | Mật khẩu cơ sở dữ liệu |
| `POSTGRES_SSLMODE` | `require` (Neon bắt buộc kết nối mã hóa) |

Chạy cục bộ không cần đặt `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_SSLMODE`: mặc định là `localhost`, `5432`, `prefer`.

## 2. Render (backend)

- Loại dịch vụ: Web Service, môi trường Docker, thư mục gốc `backend` (dùng `backend/Dockerfile`).
- Health check path: `/api/health` (công khai, chỉ trả trạng thái).
- Cổng: Render đặt biến `PORT`, backend tự dùng (mặc định 8080).

| Biến | Ý nghĩa |
|---|---|
| `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_SSLMODE` | Kết nối cơ sở dữ liệu (xem mục 1) |
| `APP_ADMIN_PASSWORD` | Mật khẩu tài khoản quản lý mặc định |
| `APP_STAFF_PASSWORD` | Mật khẩu tài khoản nhân viên mặc định |
| `LLM_BASE_URL` | Địa chỉ API tương thích OpenAI của mô hình |
| `LLM_API_KEY` | Khóa API của mô hình |
| `LLM_MODEL` | Tên mô hình |
| `FB_APP_SECRET` | Khóa bí mật ứng dụng Meta (xác thực chữ ký webhook) |
| `FB_VERIFY_TOKEN` | Mã xác minh webhook do bạn tự đặt |
| `FB_PAGE_ACCESS_TOKEN` | Mã truy cập Fanpage để gửi tin Messenger |
| `REPLY_WORKER_ENABLED` | `true` (mặc định). Đặt `false` thì backend vẫn nhận và lưu tin nhưng bot **không trả lời** |
| `REPLY_IDLE_POLL_MS` | `600000` trên gói miễn phí: lúc rảnh chỉ quét hàng đợi mỗi 10 phút để Neon được ngủ; webhook có tin mới thì worker thức dậy ngay và quét mỗi giây trong 2 phút |

> **Lưu ý gói Free của Render:** dịch vụ tắt sau 15 phút không có yêu cầu, nên **lần gọi đầu sau khi ngủ sẽ chậm** (có thể vài chục giây). Webhook Messenger lần đầu có thể bị trễ. Cách giảm: ping định kỳ vào `/api/health` (việc DEP-03).

## 3. Vercel (web)

- Thư mục gốc dự án (Root Directory): `frontend`.
- Lệnh build và khởi chạy mặc định của Next.js.

| Biến | Ý nghĩa |
|---|---|
| `BACKEND_URL` | Địa chỉ HTTPS của backend trên Render |
| `AUTH_SECRET` | Chuỗi ngẫu nhiên dài (từ 16 ký tự, nên từ 32) để mã hóa cookie đăng nhập |

Không đặt `COOKIE_INSECURE` khi triển khai thật (cookie đăng nhập phải có cờ `Secure` trên HTTPS).

## 4. Thứ tự làm gợi ý

1. Neon: tạo cơ sở dữ liệu, ghi lại thông tin kết nối.
2. Render: tạo Web Service Docker, đặt các biến ở mục 2, chờ build xong, mở `<địa-chỉ-backend>/api/health` phải thấy trạng thái UP.
3. Vercel: đặt `BACKEND_URL` và `AUTH_SECRET`, triển khai, thử đăng nhập.
4. Meta (bạn tự làm trên developers.facebook.com, mục Messenger → Webhooks):
   - Callback URL: `<địa-chỉ-backend>/webhooks/facebook`; Verify token: đúng giá trị `FB_VERIFY_TOKEN` đã đặt ở Render.
   - Đăng ký trường `messages` cho Fanpage.
   - Nhắn thử Fanpage bằng tài khoản có vai trò trong ứng dụng; xem trang **Hội thoại** trên web để thấy tin và trạng thái trả lời.
5. Chạy `node scripts/smoke-test.mjs <địa-chỉ-backend> <địa-chỉ-web>` để kiểm tra nhanh.

### Luồng trả lời Messenger khi deploy

Webhook chỉ kiểm tra chữ ký, lưu tin (PENDING) rồi trả 200. Ngay sau đó worker được đánh thức, soạn câu trả lời (kèm tối đa 10 tin gần nhất trong 6 giờ để hiểu ngữ cảnh), báo "đang soạn" cho khách rồi gửi qua Send API. Trong một hội thoại, các tin được trả lời lần lượt theo thứ tự.
Nếu Render đang ngủ, lần nhắn đầu có thể chậm khoảng một phút; Meta sẽ gửi lại webhook nếu lần đầu hết thời gian chờ, tin không bị trùng nhờ loại trùng theo mã tin.
Tin bot trả lời lỗi (ví dụ khóa LLM hết hạn) hiện nhãn đỏ ở trang Hội thoại; sau khi sửa cấu hình, bấm **Bot trả lời lại** (chỉ với tin trong 20 giờ gần đây).

## 5. Trạng thái kiểm tra

- Backend đã chạy trên Render (khu vực Singapore) bằng ảnh Docker này.
- Cấu hình kết nối Postgres đã giữ mặc định cũ cho chạy cục bộ và CI.
