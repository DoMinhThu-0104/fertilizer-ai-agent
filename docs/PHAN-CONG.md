# Phân công và thứ tự gộp

Mỗi nhánh làm một việc nhỏ, có một issue, một Pull Request vào `develop`, và do người khác vai duyệt (A duyệt B, B duyệt C, C duyệt A). Nhóm 2 người: B và C gộp thành một người.

| Vai | Phụ trách | Nhánh |
|---|---|---|
| A (Thư): backend, PM | cơ sở dữ liệu, bảo mật, tài liệu | a-07, a-08, a-09, a-10, docs-01 |
| B: AI, phân tích nghiệp vụ | công cụ cho AI, chống chèn chỉ dẫn, thực nghiệm | ai-03, ai-04, ai-05 |
| C: giao diện, kiểm thử, báo cáo | web, app, kiểm thử | fe-01 … fe-04, test-01 |

## Thứ tự gộp (bắt buộc với nhóm backend, vì nhánh sau dùng mã của nhánh trước)
1. `a-07-nhat-ky-kiem-soat`
2. `a-08-du-lieu-nghiep-vu`
3. `ai-03-cong-cu-tra-cuu` (cần 1, 2)
4. `a-09-lien-ket-khach` (cần 1, 2)
5. `ai-04-chong-chen-kiem-duyet-dau-ra` (cần 1)
6. `a-10-phan-quyen-phe-duyet` (cần 1)

Nhánh backend độc lập về git nên gộp kiểu nào cũng được. Nhánh frontend xếp chồng (fe-02 xây trên fe-01, fe-03 trên fe-02, fe-04 trên fe-01), nên gộp bằng "Create a merge commit" hoặc "Rebase and merge", không dùng Squash.

Nhóm frontend: `fe-01` trước, rồi `fe-02`, `fe-03`, `fe-04` (fe-03 cần fe-02). Nhóm `test-01`, `ai-05`, `docs-01` gộp lúc nào cũng được.

Sau mỗi lần gộp, người mở nhánh kế tiếp chạy `git fetch && git rebase origin/develop`.
Trước khi gộp nhóm backend: `cd backend && ./mvnw test`. Nhóm frontend: `cd frontend && npm ci && npx tsc --noEmit && npx next build`.
Mã Java trong các nhánh này được viết nhưng chưa biên dịch trong môi trường soạn thảo, nên bước `./mvnw test` là bắt buộc.

## Cách đẩy lên GitHub
```
git clone https://github.com/DoMinhThu-0104/fertilizer-ai-agent.git && cd fertilizer-ai-agent
git fetch /đường/dẫn/fertilizer-ai-agent.bundle 'refs/heads/feature/*:refs/heads/feature/*'
git checkout develop && git pull
GH_A=<tên gh> GH_B=<tên gh> GH_C=<tên gh> ./scripts/create-issues.sh   # tạo issue, gán người
ROLE=A ./scripts/push-all.sh && ROLE=A ./scripts/create-prs.sh          # mỗi người chạy với vai của mình
```
(Script nằm trong nhánh docs-01; nếu chưa có trên máy thì `git checkout feature/docs-01-huong-dan-nhom-va-issue -- scripts docs`.)
