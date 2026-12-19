-- FE-08: tri thức do quản lý nhập (bot tra bằng công cụ tra_cuu_kien_thuc) và cài đặt bot.
CREATE TABLE knowledge_item (
    id          BIGSERIAL PRIMARY KEY,
    title       VARCHAR(120) NOT NULL,
    body        VARCHAR(2000) NOT NULL,
    updated_by  TEXT NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_knowledge_updated ON knowledge_item (updated_at DESC);

CREATE TABLE bot_setting (
    key    TEXT PRIMARY KEY,
    value  TEXT NOT NULL
);
-- bot_enabled: true thì bot trả lời tự động. max_discount_percent: 0 vì mã hiện chưa có quy định giảm giá nào
-- (mọi yêu cầu giảm giá đang được chuyển nhân viên duyệt).
INSERT INTO bot_setting (key, value) VALUES ('bot_enabled', 'true'), ('max_discount_percent', '0');
