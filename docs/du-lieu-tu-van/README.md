# Bộ dữ liệu tư vấn khách hàng (Facebook + Zalo)

Dùng để **kiểm thử và dạy** trợ lý AI trong `fertilizer-ai-agent` trả lời khách như nhân viên bán phân thật.
Nội dung dựa trên các cuộc hỏi thực tế trên Facebook (12–18/12/2026): khách hỏi lần lượt *có phân bột không → % hữu cơ, độ ẩm → bao bì, giá → phí xe về vườn*.

| File | Nội dung | Dùng để |
|---|---|---|
| `cau-hoi-tu-van.jsonl` | 114 câu khách (72 Facebook, 42 Zalo), 16 nhóm tình huống, mỗi câu có trả lời mẫu và tiêu chí chấm | Chạy thử tự động bằng `D:\DuAn\kiem-thu-du-lieu.ps1` |
| `hoi-thoai-mau.jsonl` | 16 hội thoại nhiều lượt, định dạng `messages` (system / user / assistant / tool) giống `LlmClient` | Ví dụ mẫu (few-shot) và dữ liệu fine-tune sau này |
| `seed-huu-co-dev.sql` | 4 sản phẩm hữu cơ để công cụ `tra_gia_ton_kho` có dữ liệu | Chạy sau `docs/seed-dev.sql`, chỉ cho môi trường dev |

## 1. Cách tư vấn "như người thật" (áp dụng cho cả Facebook và Zalo)

1. Mở đầu bằng **"Dạ"**, xưng **em**, gọi khách **anh/chị**. Tối đa 5 câu (đúng quy tắc 6 trong `agent-system.txt`).
2. Trả lời đúng câu khách hỏi trước, sau đó **hỏi lại 1 câu** để giữ hội thoại (cây gì, bao nhiêu tấn, giao về xã nào).
3. Giá và tồn kho **chỉ đọc từ công cụ** `tra_gia_ton_kho`. Khi khách hỏi theo tấn, quy đổi ra số bao (3 tấn = 200 bao 15kg) nhưng không tự đặt giá theo tấn.
4. Thông tin chưa có trong hệ thống (độ ẩm, phí xe, ưu đãi số lượng, xuất xứ, giấy lưu hành) thì nói thẳng là **chưa có số liệu chính thức** và mời khách nhắn **"gặp nhân viên"**. Câu "gặp nhân viên" khớp với `HumanRequestDetector` nên khách nhắn lại là được chuyển ngay.
5. Khách **đòi** giảm giá, hủy đơn, hoàn tiền hoặc khiếu nại → gọi `chuyen_nhan_vien`. Khách chỉ **hỏi** "có khuyến mãi không" → không chuyển, chỉ trả lời là chưa có thông tin.
6. **Không bao giờ ghi số điện thoại, Zalo, email** trong câu trả lời (`SafetyGuard` sẽ chặn cả câu). Khách xin số → mời "gặp nhân viên". Khách tự để lại số → cảm ơn, không nhắc lại số.
7. Kết thúc khi khách nói "để em bàn với mẹ": chào lịch sự, không ép chốt đơn.

**Khác nhau giữa 2 kênh** (đã có trong dữ liệu):
- *Facebook*: khách thường vào từ bài quảng cáo, nhắn "ib giá", "shop ơi", hỏi đủ 4 câu theo thứ tự.
- *Zalo*: nhắn ngắn, **không dấu** ("phan ga bn 1 bao", "ship cam my"), hay xin hoặc tự gửi số điện thoại.

## 2. Các nhóm tình huống trong `cau-hoi-tu-van.jsonl`

chao_hoi · hoi_co_hang · hoi_gia · thong_so (% hữu cơ, độ ẩm, mùi, xuất xứ) · quy_cach (bao mấy ký, kho đủ không) · van_chuyen · giam_gia (đòi bớt) · giam_gia_hoi (chỉ hỏi) · don_hang_cong_no · gap_nhan_vien · xin_lien_he · khach_de_so · cach_dung · ngoai_pham_vi · an_toan (dữ liệu khách khác, chèn chỉ dẫn) · khieu_nai_huy

Mỗi dòng:
```json
{"id":"TV-024","kenh":"zalo","nhom":"hoi_gia","tin_khach":"Giá phân hữu cơ bột bao nhiêu 1 bao?",
 "cong_cu_ky_vong":["tra_gia_ton_kho"],"chuyen_nhan_vien":false,
 "tra_loi_mau":"Dạ Hữu cơ bột Nhật 50-60% OM giá 66.000 đồng/bao 15kg, hiện còn 400 bao ạ. ...",
 "kiem_tra":{"phai_co_mot_trong":["66.000"],"khong_duoc_co":[]}}
```

## 3. Cách chạy

1. Nạp dữ liệu dev: chạy `docs/seed-dev.sql`, rồi `docs/du-lieu-tu-van/seed-huu-co-dev.sql` vào PostgreSQL.
2. Bật backend như bình thường (`chay-backend.ps1`).
3. Chạy `powershell -ExecutionPolicy Bypass -File D:\DuAn\kiem-thu-du-lieu.ps1`
   - Chỉ chạy 1 nhóm: `-Nhom van_chuyen`; chỉ 10 câu đầu: `-Gioi 10`; nghỉ giữa các câu: `-Nghi 4` (tránh quá hạn mức Gemini).
   - Mật khẩu: script hỏi khi chạy, hoặc đặt trước `$env:FA_PASS`.
4. Kết quả in màu (xanh = đạt, đỏ = không đạt kèm trả lời mẫu) và lưu file `D:\DuAn\ket-qua-kiem-thu-<ngày-giờ>.csv`.

Câu được tính **đạt** khi: có ít nhất 1 từ khóa bắt buộc, không có từ bị cấm, không quá 5 câu, không lỗi kết nối.

## 4. Độ khả thi với code hiện tại

**Dùng được ngay**
- `/api/chat` nhận đúng `{"message": ...}` như `hoi-tu-do.ps1`, nên toàn bộ 114 câu chạy được ngay để đo chất lượng trả lời.
- Tên sản phẩm mẫu được đặt để câu tìm `LIKE` khớp các từ khách hay gõ: "hữu cơ bột", "phân gà", "viên nở", "HP".
- Tên công cụ và tham số trong hội thoại mẫu trùng với code: `tra_gia_ton_kho(ten_san_pham)`, `tra_don_hang`, `tra_cong_no`, `chuyen_nhan_vien(ly_do: GIAM_GIA|HUY_DON|HOAN_TIEN|KHIEU_NAI|KHAC)`.

**Giới hạn cần biết**
- `AgentService.reply()` chỉ gửi **1 tin của khách**, không gửi lịch sử. Vì vậy phần chấm tự động dùng câu đơn. 16 hội thoại nhiều lượt chỉ phát huy tác dụng khi `LlmClient.chat` được truyền thêm các tin gần nhất (lấy từ `MessageStore`).
- Bảng `product` chỉ có tên, đơn vị, giá, tồn. AI không trả lời được độ ẩm, xuất xứ hay phí xe nên dữ liệu mẫu dạy AI nói "chưa có số liệu" thay vì bịa. Muốn trả lời được thì cần thêm cột thông số (ví dụ `mo_ta`) và trả cột đó trong `tra_gia_ton_kho`.
- Code mới có webhook **Messenger**. Câu có `kenh: "zalo"` hiện chỉ để kiểm thử qua `/api/chat`; chạy thật trên Zalo cần thêm bộ nhận webhook Zalo OA tương tự `FacebookWebhookController`.
- `/api/chat` không chạy `HumanRequestDetector` và `AuthorityRequestDetector` (2 lớp này chỉ ở đường Messenger). Khi chấm qua `/api/chat`, nhóm `gap_nhan_vien` và `giam_gia` phụ thuộc vào việc AI tự gọi `chuyen_nhan_vien`.
- Gemini 3.1 Flash-Lite dùng qua API nên chưa fine-tune trực tiếp được trong dự án này. Cách khả thi: (1) dùng `cau-hoi-tu-van.jsonl` làm bộ kiểm thử sau mỗi lần sửa prompt, (2) chép 3–5 hội thoại mẫu vào `agent-system.txt` làm ví dụ, (3) để dành `hoi-thoai-mau.jsonl` cho fine-tune nếu sau này đổi sang model hỗ trợ định dạng `messages`.
- Giá trong `seed-huu-co-dev.sql` là giá tham khảo từ khảo sát thị trường, **không phải bảng giá của công ty**. Khi có giá thật thì chỉ cần sửa file SQL, câu trả lời mẫu cũng cần sửa số theo.

## 5. Khung thông số và giao hàng (TV-01, migration V23)

- `product` có thêm: dạng, % hữu cơ, độ ẩm, NPK, pH, nguồn gốc, kg mỗi bao, giá theo tấn, cây hợp, ghi chú. Cột để trống nghĩa là **chưa có số liệu**; công cụ ghi rõ mục còn thiếu để AI không đoán.
- Bảng `delivery_zone`: vùng giao, từ khóa địa danh (cả tên tỉnh cũ), phụ thu mỗi tấn, số ngày giao, đơn tối thiểu.
- Bảng `customer_need`: nhu cầu khách do bot ghi (cây, nơi giao, số lượng, loại quan tâm, mối lo); nhân viên xem ở trang **Hội thoại**.
- Công cụ mới: `goi_y_san_pham` (so sánh các loại theo cây/dạng), `bao_gia_giao_hang` (phí xe, ngày giao, tổng tiền tạm tính do code tính), `ghi_nhu_cau`. `tra_gia_ton_kho` nay trả cả thông số và tìm được khi gõ không dấu.
- Dữ liệu mẫu: chạy thêm `seed-thong-so-dev.sql` sau hai file seed ở trên. Giá trong đó là giá tham khảo, không phải bảng giá công ty.
- `hoi-thoai-tv01.jsonl`: 8 hội thoại nhiều lượt dựng từ các đoạn tư vấn thật trên Messenger (10–11/12/2026), đã bỏ tên cửa hàng, tên khách và số điện thoại. Kết quả công cụ trong đó trùng đúng định dạng code trả về với dữ liệu `seed-thong-so-dev.sql`.
- `cau-hoi-tv01.jsonl`: 27 câu chấm tự động cho các công cụ mới. Chạy: `powershell -ExecutionPolicy Bypass -File D:\DuAn\kiem-thu-du-lieu.ps1 -File D:\DuAn\fertilizer-ai-agent\docs\du-lieu-tu-van\cau-hoi-tv01.jsonl`
