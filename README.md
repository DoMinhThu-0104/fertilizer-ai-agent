<div align="center">

# Fertilizer AI Agent

**Trợ lý AI chăm sóc khách hàng trên Messenger và web quản trị cho doanh nghiệp phân bón**

Đồ án chuyên ngành Công nghệ phần mềm: *Ứng dụng AI trong vận hành doanh nghiệp*

[![Backend CI](https://github.com/DoMinhThu-0104/fertilizer-ai-agent/actions/workflows/backend-ci.yml/badge.svg)](https://github.com/DoMinhThu-0104/fertilizer-ai-agent/actions/workflows/backend-ci.yml)
![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)
![Next.js](https://img.shields.io/badge/Next.js-16-000000?logo=nextdotjs&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)

[Bản chạy thử](https://fertilizer-ai-agent-nine.vercel.app) · [Triển khai](docs/trien-khai.md) · [Kết nối Messenger](docs/meta-messenger-setup.md) · [API xác thực](docs/API-XAC-THUC.md)

</div>

---

## Mục lục

- [Giới thiệu](#giới-thiệu)
- [Tính năng](#tính-năng)
- [Kiến trúc](#kiến-trúc)
- [Luồng xử lý một tin nhắn](#luồng-xử-lý-một-tin-nhắn)
- [Công nghệ](#công-nghệ)
- [Cấu trúc thư mục](#cấu-trúc-thư-mục)
- [Bắt đầu nhanh](#bắt-đầu-nhanh)
- [Cấu hình](#cấu-hình)
- [Kiểm thử](#kiểm-thử)
- [Triển khai](#triển-khai)
- [Đánh giá mô hình](#đánh-giá-mô-hình)
- [Tài liệu](#tài-liệu)
- [Hạn chế hiện tại](#hạn-chế-hiện-tại)
- [Bảo mật](#bảo-mật)
- [Quy ước đóng góp](#quy-ước-đóng-góp)
- [Nhóm thực hiện](#nhóm-thực-hiện)

## Giới thiệu

Đại lý phân bón nhận nhiều tin nhắn hỏi giá, tồn kho, đơn hàng và công nợ qua Fanpage. Trả lời thủ công thì chậm
và dễ sai. Dự án gồm hai phần:

1. **Bot chăm sóc khách hàng trên Messenger.** Trả lời các câu lặp lại bằng dữ liệu thật của doanh nghiệp.
   Những việc bot không có quyền quyết (giảm giá, hủy đơn, hoàn tiền, khiếu nại) được chuyển cho nhân viên.
2. **Web quản trị** cho nhân viên và quản lý: tiếp nhận hội thoại, duyệt yêu cầu vượt quyền, quản lý sản phẩm,
   khách hàng, đơn hàng, tri thức, tài khoản và xem nhật ký kiểm soát.

Nguyên tắc thiết kế:

| Nguyên tắc | Cách thực hiện |
|---|---|
| **Số liệu do mã lấy, không do AI nhớ** | Mô hình chỉ gọi công cụ; giá, tồn, tổng tiền, công nợ đọc từ cơ sở dữ liệu |
| **Việc vượt quyền do mã chặn** | Nhận diện giảm giá, hủy đơn, hoàn tiền, khiếu nại, xin gặp người trước khi gọi AI |
| **Danh tính khách do hệ thống đặt** | Công cụ tra đơn và công nợ không có tham số mã khách; khách phải liên kết bằng mã một lần |
| **Không mất tin nhắn** | Webhook chỉ lưu tin rồi trả 200; hàng đợi trong PostgreSQL xử lý, thử lại, bỏ tin quá hạn |
| **Mọi việc đều truy vết được** | Nhật ký kiểm soát chỉ ghi thêm, không lưu nội dung nhạy cảm |

## Tính năng

**Bot trên Messenger**

- Nhận tin qua webhook, xác minh chữ ký `X-Hub-Signature-256` (HMAC-SHA256), chống trùng theo `mid`.
- Hàng đợi trả lời trong bảng `message`: lấy việc bằng `FOR UPDATE SKIP LOCKED`, thuê tin 300 giây, thử lại giãn dần, tối đa 5 lượt, tin quá 20 giờ chuyển hết hạn (Meta chỉ cho nhắn lại trong 24 giờ).
- Mô hình ngôn ngữ gọi công cụ: tra giá và tồn kho, tra đơn hàng, tra công nợ, liên kết khách, gợi ý sản phẩm theo cây trồng, báo giá giao hàng theo vùng, ghi nhu cầu khách, tra cứu kiến thức, chuyển nhân viên.
- Chống chèn chỉ dẫn ở đầu vào, kiểm duyệt đầu ra (mã canary, số điện thoại, email, dãy số dài).
- Liên kết khách bằng mã 8 ký tự dùng một lần, hạn 15 phút, chỉ lưu băm, khóa sau 5 lần nhập sai.
- Bot không tự tạo đơn, không tự giảm giá; khi khách đồng ý, bot chuyển nhân viên chốt đơn.

**Web quản trị**

- Đăng nhập, đăng ký chờ duyệt, đăng nhập Google; vai trò `STAFF` và `MANAGER`.
- Hộp thư và chuyển người: tiếp nhận, trả lời trực tiếp, trả lại cho AI, thử lại tin lỗi.
- Duyệt yêu cầu vượt quyền (giảm giá, hủy đơn, hoàn tiền) và ghi quyết định có truy vết.
- Sản phẩm, khách hàng, đơn hàng (trừ tồn kho trong giao dịch, hủy đơn hoàn tồn).
- Tri thức kỹ thuật cho bot, giới hạn và công tắc bật tắt bot.
- Quản lý tài khoản, nhật ký kiểm soát, tổng quan số liệu, chat thử với bot.
- Có thể cài như ứng dụng trên điện thoại (PWA) hoặc đóng gói APK bằng Capacitor, xem [mobile/README.md](mobile/README.md).

## Kiến trúc

```mermaid
flowchart LR
    fb["Messenger<br/>(Meta)"] -- "webhook<br/>HMAC-SHA256" --> api
    subgraph be["Backend · Spring Boot 4 · Java 21"]
      api["Webhook và API"] --> q[("Hàng đợi<br/>trong PostgreSQL")]
      q --> w["ReplyWorker"]
      w --> ag["AgentService<br/>+ công cụ"]
    end
    ag -- "chat/completions" --> llm["Mô hình ngôn ngữ<br/>(API tương thích OpenAI)"]
    ag --> db[("PostgreSQL<br/>Flyway V10–V23")]
    w -- "Send API" --> fb
    web["Web Next.js 16<br/>(Vercel)"] -- "proxy /api/backend<br/>Bearer token" --> api
```

- Cơ sở dữ liệu chỉ đổi bằng migration Flyway mới trong `backend/src/main/resources/db/migration`.
- Web giữ token trong cookie `httpOnly` mã hóa AES-256-GCM; mọi lời gọi dữ liệu đi qua proxy chỉ cho phép các đường dẫn đã liệt kê. Backend vẫn kiểm tra lại quyền ở từng điểm vào.
- Ghi chi tiết luồng từng chức năng nằm trong mã nguồn theo gói: `facebook`, `chat`, `llm`, `lookup`, `approval`, `auth`, `catalog`, `knowledge`, `settings`, `stats`, `audit`.

## Luồng xử lý một tin nhắn

1. Meta gửi `POST /webhooks/facebook`; backend xác minh chữ ký, lưu tin (bỏ qua nếu trùng `mid`), trả 200 ngay.
2. `ReplyWorker` lấy tin cũ nhất còn mở của từng hội thoại.
3. `ReplyService` đi qua các cổng theo thứ tự: hội thoại đã chuyển người, bot bị tắt, khách xin gặp người, yêu cầu vượt quyền, tin chỉ có tệp đính kèm.
4. Nếu qua hết, `AgentService` chặn chèn chỉ dẫn, gọi mô hình kèm công cụ (tối đa 5 vòng), rồi kiểm duyệt đầu ra.
5. Câu trả lời được cắt theo độ dài cho phép, gửi qua Send API và lưu lại.
6. Lỗi thì thử lại 10, 20, 40 giây… (trần 300 giây); quá 5 lượt thì đánh dấu lỗi để nhân viên bấm thử lại.

## Công nghệ

| Tầng | Công nghệ |
|---|---|
| Backend | Java 21, Spring Boot 4.1 (Web MVC, Security, JDBC), Flyway |
| Cơ sở dữ liệu | PostgreSQL 17 (Neon khi triển khai) |
| Web | Next.js 16, React 19, Tailwind CSS 4, Recharts, TypeScript |
| Mô hình trả lời | HoaBien tự train (thư mục [hoabien/](hoabien/)); để so sánh: API tương thích OpenAI (Gemini Flash-Lite), Qwen3-4B tinh chỉnh QLoRA |
| Di động | PWA, Capacitor |
| Hạ tầng | Docker Compose (cục bộ), Render (backend), Vercel (web), GitHub Actions |
| Kiểm thử | JUnit 5 + Spring Boot Test, script webhook, smoke test |

## Cấu trúc thư mục

```text
fertilizer-ai-agent/
├── backend/             Spring Boot API (webhook, hàng đợi, agent, công cụ, bảo mật)
│   └── src/             mã nguồn, migration Flyway, test
├── frontend/            Web quản trị Next.js
│   ├── app/             các trang (inbox, handoff, approvals, products, orders, ...)
│   ├── components/ lib/ thành phần dùng chung, gọi API, phiên đăng nhập
│   └── public/          biểu tượng, manifest PWA
├── hoabien/             Trợ lý HoaBien tự train (hồi quy logistic, XGBoost, Transformer nhỏ), gọi qua MCP
├── mobile/              PWA và gói Capacitor
├── eval/                bộ chạy so sánh các cấu hình mô hình
├── notebooks/kaggle/    notebook tinh chỉnh mô hình tư vấn
├── docs/                tài liệu triển khai, Meta, E2E, dữ liệu tư vấn, phân công
├── scripts/             script webhook E2E, smoke test, kiểm tra trước triển khai, tạo issue và pull request
├── compose.yaml         PostgreSQL cục bộ
├── render.yaml          cấu hình dịch vụ trên Render
└── .env.example         mẫu biến môi trường
```

## Bắt đầu nhanh

### Yêu cầu

| Công cụ | Phiên bản | Dùng cho |
|---|---|---|
| Docker Desktop hoặc Docker Engine + Compose v2 | mới | PostgreSQL cục bộ |
| JDK | 21 | Backend |
| Node.js | 20+ | Web |

### 1. Cơ sở dữ liệu

```powershell
git clone https://github.com/DoMinhThu-0104/fertilizer-ai-agent.git
cd fertilizer-ai-agent
Copy-Item .env.example .env      # đặt mật khẩu cục bộ trong .env
docker compose up -d             # PostgreSQL tại 127.0.0.1:5432
```

### 2. Backend

```powershell
cd backend
.\mvnw.cmd spring-boot:run       # http://localhost:8080 ; Flyway tự tạo bảng
```

Kiểm tra: `GET http://localhost:8080/api/health` trả `{"status":"UP"}`.
Linux/macOS dùng `./mvnw spring-boot:run`.

### 3. Web

```powershell
cd frontend
npm install
npm run dev                      # http://localhost:3000
```

Biến môi trường của backend (khóa mô hình, khóa Meta, mật khẩu tài khoản mặc định) xem mục [Cấu hình](#cấu-hình).
Không có khóa mô hình thì backend vẫn chạy, nhưng bot sẽ trả câu dự phòng.

### 4. Trợ lý HoaBien tự train

```powershell
cd hoabien
.\chay_web.bat                   # trang chat http://127.0.0.1:8000, MCP cổng 8002
```

Backend chạy trên cùng máy mặc định gọi HoaBien qua MCP. Bản trên Render cũng dùng HoaBien, chạy ở dịch vụ riêng có khóa (`hoabien/may_chu_mang.py`). Đặt `AI_ENGINE=llm` để dùng mô hình ngôn ngữ qua API khi cần so sánh.

## Cấu hình

Giá trị bí mật đặt trong `.env` (đã nằm trong `.gitignore`) hoặc trên từng nền tảng triển khai, **không ghi vào Git**.
Danh sách đầy đủ và ý nghĩa: [docs/trien-khai.md](docs/trien-khai.md).

| Biến | Mô tả |
|---|---|
| `POSTGRES_HOST` · `POSTGRES_PORT` · `POSTGRES_DB` · `POSTGRES_USER` · `POSTGRES_PASSWORD` · `POSTGRES_SSLMODE` | Kết nối cơ sở dữ liệu |
| `APP_ADMIN_PASSWORD` · `APP_STAFF_PASSWORD` | Mật khẩu tài khoản quản lý và nhân viên mặc định |
| `LLM_BASE_URL` · `LLM_API_KEY` · `LLM_MODEL` | Mô hình ngôn ngữ (giao thức tương thích OpenAI) |
| `FB_APP_SECRET` · `FB_VERIFY_TOKEN` · `FB_PAGE_ACCESS_TOKEN` | Ứng dụng Meta và Fanpage |
| `REPLY_WORKER_ENABLED` | `false` thì vẫn nhận và lưu tin nhưng bot không trả lời |
| `REPLY_IDLE_POLL_MS` | Chu kỳ quét hàng đợi lúc rảnh (để cơ sở dữ liệu gói miễn phí được ngủ) |

Kết nối Messenger: [docs/meta-messenger-setup.md](docs/meta-messenger-setup.md).

## Kiểm thử

| Lệnh | Phạm vi |
|---|---|
| `cd backend && ./mvnw test` | Kiểm thử backend (JUnit 5, Spring Boot Test, PostgreSQL) |
| `FB_APP_SECRET=... ./scripts/e2e-webhook.sh http://localhost:8080 "Giá NPK bao nhiêu?"` | Webhook có chữ ký: tin hợp lệ, tin trùng, chữ ký sai |
| `node scripts/smoke-test.mjs <backend-url> <frontend-url>` | Kiểm tra chỉ đọc sau khi triển khai |
| `cd frontend && npm run lint` | Kiểm tra kiểu TypeScript |

GitHub Actions chạy [Backend CI](.github/workflows/backend-ci.yml) và [kiểm tra web](.github/workflows/frontend.yml)
trên mỗi pull request. Kịch bản thử trên Messenger thật: [docs/E2E-MESSENGER.md](docs/E2E-MESSENGER.md).

## Triển khai

Neon (PostgreSQL) + Render (backend Docker) + Vercel (web). Từng bước, bảng biến môi trường và lưu ý gói miễn phí:
[docs/trien-khai.md](docs/trien-khai.md). Chạy `node scripts/predeploy-check.mjs` trước khi đẩy lên.

## Đánh giá mô hình

Thư mục [eval/](eval/README.md) gửi cùng một bộ câu hỏi tới nhiều cấu hình (Qwen gốc, Qwen tinh chỉnh, Gemini có và không có dữ liệu)
rồi chấm tự động theo luật từ khóa. Script không tạo số liệu: kết quả chỉ có khi bạn chạy. Dữ liệu tư vấn và hội thoại mẫu
nằm trong [docs/du-lieu-tu-van](docs/du-lieu-tu-van/README.md); notebook tinh chỉnh ở [notebooks/kaggle](notebooks/kaggle/README.md).
Khi thử với mô hình ngoài chỉ dùng dữ liệu giả.

## Tài liệu

| Tài liệu | Nội dung |
|---|---|
| [Triển khai](docs/trien-khai.md) | Neon, Render, Vercel, biến môi trường |
| [Kết nối Messenger](docs/meta-messenger-setup.md) | Ứng dụng Meta, Fanpage, đường hầm HTTPS |
| [E2E Messenger](docs/E2E-MESSENGER.md) | Kịch bản thử với Messenger thật |
| [API xác thực](docs/API-XAC-THUC.md) | Đăng ký, đăng nhập, token, duyệt tài khoản |
| [Kiểm kê backend](docs/kiem-ke-backend.md) | Danh sách thành phần backend |
| [Dữ liệu tư vấn](docs/du-lieu-tu-van/README.md) | Bộ câu hỏi và hội thoại mẫu |
| [Phân công](docs/PHAN-CONG.md) | Phân công nhóm và quy trình gộp nhánh |

## Hạn chế hiện tại

- Ứng dụng Meta đang ở chế độ phát triển: chỉ tài khoản có vai trò trong ứng dụng nhắn được với bot. Muốn phục vụ khách thật cần xét duyệt ứng dụng của Meta.
- Chưa chạy với khách thật nên chưa có số liệu hiệu quả kinh doanh.
- Tra cứu tri thức theo từ khóa, chưa tìm kiếm ngữ nghĩa.
- Chống chèn chỉ dẫn dựa trên danh sách cụm từ; an toàn chủ yếu dựa vào việc dữ liệu nhạy cảm không đưa vào ngữ cảnh và công cụ lấy danh tính từ hệ thống.
- Duyệt yêu cầu vượt quyền chỉ ghi quyết định; việc áp dụng mức giảm hay hủy đơn do nhân viên làm tiếp.
- Trang Marketing và Cổng khách dùng dữ liệu mẫu; một số trang hiện dữ liệu mẫu khi không gọi được backend.
- Qwen tinh chỉnh là thử nghiệm, chưa nối vào Messenger. Bot trên Messenger dùng mô hình qua API.
- Hạ tầng gói miễn phí: backend trên Render tự ngủ khi không có truy cập nên lần gọi đầu chậm.

## Bảo mật

- Không commit `.env`, khóa API, mã Meta hay chuỗi kết nối; `.gitleaks.toml` hỗ trợ quét bí mật.
- Mật khẩu băm; token đăng nhập, mã liên kết chỉ lưu băm SHA-256; token hạn 8 giờ, thu hồi khi đăng xuất.
- Khóa tài khoản 15 phút sau 5 lần đăng nhập sai; CSRF bật cho phiên cookie.
- Webhook fail closed: thiếu khóa ứng dụng hoặc sai chữ ký thì từ chối.
- Nhật ký chỉ ghi tên tham số công cụ, không ghi nội dung tin, số điện thoại hay công nợ.

Phát hiện lỗ hổng: vui lòng liên hệ riêng với người duy trì qua GitHub thay vì mở issue công khai.

## Quy ước đóng góp

- Nhánh: `feature/<mã-việc>-<mô-tả>`, `fix/<mô-tả>`, `docs/<mô-tả>`; một pull request nhỏ cho mỗi việc.
- Schema chỉ đổi bằng migration Flyway **mới** (`V<số>__mo_ta.sql`), không sửa migration đã phát hành.
- Thay đổi backend phải có kiểm thử.
- Không đưa tệp tạm, nhật ký, `.env` hay khóa lên Git.
- Chi tiết quy trình gộp: [docs/PHAN-CONG.md](docs/PHAN-CONG.md).

## Nhóm thực hiện

Giảng viên hướng dẫn: ThS. Nguyễn Mạnh Hùng.

Sinh viên thực hiện: Đỗ Minh Thư.

---

<div align="center">
Đồ án chuyên ngành Công nghệ phần mềm, Trường Đại học Công nghệ TP.HCM (HUTECH)
</div>
