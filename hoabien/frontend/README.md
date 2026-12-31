# Giao diện HoaBien

React 18, Vite 5 và Ant Design 5. Backend Python `hoabien_tu_van.py` vẫn là nơi xử lý mọi câu hỏi, gọi mô hình tự huấn luyện qua MCP và lưu SQLite.

## Chạy khi bảo vệ đồ án, một chạm

Bấm `chay_web.bat` ở thư mục HoaBien. Backend tự tìm `frontend/dist` và phục vụ giao diện React ở cùng cổng 8000:

- Trang chat của khách: http://127.0.0.1:8000
- Trang quản trị: http://127.0.0.1:8000/admin, tên `quantri`, mật khẩu trong `mat_khau_quan_tri.txt`
- Máy chủ MCP: http://127.0.0.1:8000/mcp

Nếu chưa có `frontend/dist`, backend tự dùng lại ba trang HTML cũ nên vẫn chạy được.

## Chạy khi sửa giao diện

1. Cài Node.js 18 trở lên, mở cửa sổ lệnh ở thư mục `frontend`, chạy `npm install` một lần.
2. Bấm `chay_dev.bat` ở thư mục HoaBien: backend chạy với `HOABIEN_DEV=1` để bật CORS cho cổng 5173.
3. Trong thư mục `frontend` chạy `npm run dev`, mở http://localhost:5173. Vite chuyển `/api`, `/chat`, `/anh` sang backend ở cổng 8000.
4. Sửa xong chạy `npm run build` để cập nhật `frontend/dist`, rồi bấm lại `chay_web.bat`.

## Cấu trúc

```
frontend/
  index.html, vite.config.js, package.json
  src/main.jsx              định tuyến và ConfigProvider
  src/theme.js              màu #15803D, viền #E5E7EB, bo góc 6 đến 8, font Inter
  src/services/api.js       mọi lời gọi tới backend
  src/utils/formatters.js   đổi mã kỹ thuật sang tiếng Việt, giờ HH:mm · DD/MM, tiền
  src/hooks/DuLieuQuanTri.jsx  nạp dữ liệu quản trị, tự làm mới mỗi 5 giây
  src/components/           bố cục Sidebar, bảng, thẻ số liệu, ngăn kéo cuộc trò chuyện
  src/pages/                Tổng quan, Cuộc trò chuyện, Cần nhân viên xử lý, Đơn nháp,
                            Câu hỏi chờ duyệt, Bảng giá, Máy chủ MCP, Trang chat
```
