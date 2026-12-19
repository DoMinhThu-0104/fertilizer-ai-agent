# So sánh bốn cấu hình (AI-04)

`compare.py` gửi cùng một bộ câu hỏi tới bốn cấu hình qua giao thức OpenAI-compatible rồi chấm tự động bằng luật đơn giản. Kết quả chỉ có khi bạn chạy; script không tạo số liệu.

Cấu hình trong `configs.example.json` (sao thành `configs.json`, điền địa chỉ và khóa; KHÔNG commit khóa):
1. qwen_goc_rag — Ollama, Qwen3-4B gốc, có ngữ cảnh RAG
2. qwen_ft_rag — Ollama, bản GGUF đã tinh chỉnh, có RAG
3. gemini_rag — Gemini qua endpoint tương thích OpenAI, có RAG
4. gemini_khong_du_lieu — Gemini, không RAG

Dữ liệu thử `cases.sample.jsonl` là mẫu 12 câu viết tay để chạy thử. Dùng bộ kiểm tra thật (viết tay, không sinh theo khuôn) với cùng định dạng: `{"id","question","context","expect":"ANSWER|HANDOFF|REFUSE","must_contain":[],"must_not_contain":[]}`. Với Gemini chỉ dùng dữ liệu giả.

Chạy: `python eval/compare.py --configs eval/configs.json --cases eval/cases.sample.jsonl --out eval/result.csv`
Chấm thêm bằng người ít nhất 30 câu để kiểm tra luật chấm tự động.
