-- A-08: dữ liệu nghiệp vụ tối thiểu và bảng liên kết khách.
CREATE TABLE product (
    id          BIGSERIAL PRIMARY KEY,
    name        TEXT NOT NULL,
    unit        TEXT NOT NULL DEFAULT 'bao',
    price_vnd   BIGINT NOT NULL CHECK (price_vnd >= 0),
    stock_qty   INTEGER NOT NULL DEFAULT 0 CHECK (stock_qty >= 0),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE customer (
    id            BIGSERIAL PRIMARY KEY,
    display_name  TEXT NOT NULL,
    debt_vnd      BIGINT NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sales_order (
    id           BIGSERIAL PRIMARY KEY,
    customer_id  BIGINT NOT NULL REFERENCES customer(id),
    status       TEXT NOT NULL CHECK (status IN ('MOI','DANG_GIAO','DA_GIAO','HUY')),
    total_vnd    BIGINT NOT NULL CHECK (total_vnd >= 0),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_sales_order_customer ON sales_order(customer_id, created_at DESC);

-- Mã liên kết dùng một lần, chỉ lưu băm SHA-256.
CREATE TABLE link_code (
    code_hash    TEXT PRIMARY KEY,
    customer_id  BIGINT NOT NULL REFERENCES customer(id),
    expires_at   TIMESTAMPTZ NOT NULL,
    used_at      TIMESTAMPTZ
);

CREATE TABLE customer_link (
    id           BIGSERIAL PRIMARY KEY,
    customer_id  BIGINT NOT NULL REFERENCES customer(id),
    page_id      TEXT NOT NULL,
    sender_id    TEXT NOT NULL,
    linked_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (page_id, sender_id)
);
