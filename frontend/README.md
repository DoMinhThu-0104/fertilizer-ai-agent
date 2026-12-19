# Giao diện web/app – fertilizer-ai-agent

Next.js 16 + Tailwind 4 + lucide + recharts (cùng stack với TERENCE). Dữ liệu hiện là **mẫu** (`lib/mock.ts`), chưa nối backend.

Chạy: `npm install && npm run dev` → http://localhost:3000

| Màn hình | Người dùng | Nỗi đau |
|---|---|---|
| `/` Tổng quan | Chủ cửa hàng | Không biết khách nào chờ lâu |
| `/handoff` | CSKH | Bot từ chối rồi không ai nhận |
| `/approvals` | Quản lý | Ngại giao việc nhạy cảm cho bot |
| `/customers` | CSKH | Ai cũng nhận mình là đại lý A |
| `/knowledge` | Kỹ thuật viên | Trả lời sai liều bón, bài cũ |
| `/marketing` | Marketing | Gửi hàng loạt bị Meta khóa |
| `/audit` | Quản lý | Tranh chấp "bot nói gì, ai cho phép" |
| `/policy` | Mọi người | Không rõ bot làm gì khi bị hỏi lạc đề |
| `/portal` | Khách (mobile) | Tra công nợ, đơn, giá, tồn của chính mình |

"App": có `manifest.webmanifest`, mở trên điện thoại chọn "Thêm vào màn hình chính". Chưa có service worker/offline.
Khi backend có API: thay `lib/mock.ts` bằng `fetch` tới Spring Boot; đăng nhập dùng session + CSRF theo kế hoạch.

## Minh bạch khi trình bày
- Mọi dữ liệu là **mẫu**; mỗi trang có biểu ngữ "DỮ LIỆU MẪU".
- Mỗi ô "Nỗi đau" ghi căn cứ: khảo sát 25 kênh (thăm dò, mẫu nhỏ) hoặc giả thuyết thiết kế chưa kiểm chứng.
- Trang Giới hạn bot là mô phỏng bằng từ khóa; luật thật chạy ở backend.
- Nút Duyệt/Từ chối chỉ đổi trạng thái hiển thị, chưa ghi vào hệ thống.
