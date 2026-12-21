-- TV-01: thông số sản phẩm, vùng giao hàng và nhu cầu khách để bot tư vấn như nhân viên bán hàng.
-- Mọi cột mới cho phép NULL: NULL nghĩa là "chưa có số liệu", bot phải nói rõ thay vì đoán.

ALTER TABLE product
    ADD COLUMN form              TEXT,                         -- dạng: bột, viên, viên nở, lỏng...
    ADD COLUMN organic_pct       SMALLINT CHECK (organic_pct BETWEEN 0 AND 100),   -- hàm lượng hữu cơ tối thiểu
    ADD COLUMN moisture_pct      SMALLINT CHECK (moisture_pct BETWEEN 0 AND 100),  -- độ ẩm tối đa
    ADD COLUMN npk               TEXT,                         -- ví dụ 3-2-2
    ADD COLUMN ph                NUMERIC(3,1) CHECK (ph BETWEEN 0 AND 14),
    ADD COLUMN origin            TEXT,                         -- nguồn nguyên liệu, xuất xứ
    ADD COLUMN kg_per_unit       NUMERIC(7,1) CHECK (kg_per_unit > 0),             -- khối lượng mỗi đơn vị bán
    ADD COLUMN price_per_ton_vnd BIGINT CHECK (price_per_ton_vnd >= 0),            -- giá giao tận vườn trong vùng không phụ thu
    ADD COLUMN suitable_crops    TEXT,                         -- cây phù hợp, cách nhau bằng dấu phẩy
    ADD COLUMN note              VARCHAR(500);                 -- điểm khác biệt: không vón cục, ủ hoai...

CREATE TABLE delivery_zone (
    id                  BIGSERIAL PRIMARY KEY,
    name                TEXT NOT NULL,
    keywords            TEXT NOT NULL,                -- tên tỉnh, huyện, xã khách hay gõ; cách nhau bằng dấu phẩy
    surcharge_vnd_per_ton BIGINT CHECK (surcharge_vnd_per_ton >= 0),   -- NULL: chưa có giá, nhân viên báo
    lead_days_min       SMALLINT CHECK (lead_days_min >= 0),
    lead_days_max       SMALLINT CHECK (lead_days_max >= 0),
    min_order_ton       NUMERIC(5,1) NOT NULL DEFAULT 1 CHECK (min_order_ton > 0),
    note                VARCHAR(300),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Nhu cầu khách do bot ghi lại trong lúc tư vấn; mỗi hội thoại một dòng, lần sau bổ sung vào.
CREATE TABLE customer_need (
    page_id     VARCHAR(64) NOT NULL,
    sender_id   VARCHAR(64) NOT NULL,
    crop        VARCHAR(120),
    location    VARCHAR(120),
    quantity    VARCHAR(120),
    product     VARCHAR(120),
    note        VARCHAR(300),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (page_id, sender_id)
);
