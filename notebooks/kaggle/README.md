# Thử nghiệm phụ: fine-tune Gemma 3 1B bằng LoRA trên Kaggle

Thử nghiệm này dùng để **so sánh trong báo cáo**, không thay bot đang chạy (Gemini + công cụ tra cứu).

| Tệp | Nội dung |
|---|---|
| `lora-gemma-tu-van.ipynb` | Notebook tải lên Kaggle |
| `build_notebook.py` | Nguồn của notebook. Sửa ở đây rồi chạy `python notebooks/kaggle/build_notebook.py` để ghi lại `.ipynb`; `--selftest` chạy thử phần dữ liệu và chấm điểm trên máy |

## Các bước trên Kaggle

1. **Tạo dataset:** kaggle.com → Datasets → New Dataset, tải lên các tệp trong `docs/du-lieu-tu-van` (`*.jsonl`). Muốn dùng đúng lời nhắc của bot thì tải thêm `backend/src/main/resources/prompts/agent-system.txt`. Để dataset ở chế độ Private.
2. **Tạo notebook:** Code → New Notebook → File → Import Notebook, chọn `lora-gemma-tu-van.ipynb`.
3. **Cài đặt notebook** (khung bên phải):
   - Accelerator: **GPU T4 x2** hoặc **P100**. Internet: **On**.
   - Add Input → Datasets: dataset vừa tạo.
   - Add Input → Models: `google/gemma-3`, chọn `Transformers` / `gemma-3-1b-it`. Lần đầu phải bấm đồng ý giấy phép Gemma trên trang model.
4. **Run All.** Cả bài mất khoảng 20–40 phút (chấm Gemma gốc, huấn luyện 3 vòng khoảng 160 mẫu, chấm lại).
5. **Lấy kết quả** ở tab Output: `so-sanh-gemma.csv` (từng câu, gốc và LoRA) và thư mục `gemma-3-1b-tu-van-lora` (adapter LoRA).

## Đưa vào báo cáo

- So điểm đạt trên `cau-hoi-tv01.jsonl` của: Gemma gốc, Gemma + LoRA, và bot thật. Bot thật chấm bằng:
  `powershell -ExecutionPolicy Bypass -File D:\DuAn\kiem-thu-du-lieu.ps1 -File D:\DuAn\fertilizer-ai-agent\docs\du-lieu-tu-van\cau-hoi-tv01.jsonl`
- Kết luận dự kiến: LoRA cải thiện giọng văn và cách hỏi lại, nhưng không thay được công cụ tra cứu vì giá, tồn kho và phí xe thay đổi theo ngày. Model tự chạy cũng cần máy chủ có GPU.
- Dữ liệu ít (khoảng 160 mẫu) và một số con số trong câu chấm điểm có trong hội thoại mẫu, nên kết quả chỉ mang tính minh họa.

## Đã kiểm tra trên máy

Phần đọc dữ liệu, dựng mẫu và chấm điểm chạy được với `--selftest` (160 mẫu, 20 mẫu nhiều lượt có dữ liệu tra cứu). Phần tải model, huấn luyện và sinh câu trả lời cần GPU nên chưa chạy thử, chỉ kiểm tra cú pháp.
