-- DATA-01: chi tiết đơn hàng (đơn giá chốt tại thời điểm đặt).
CREATE TABLE order_item (
    id              BIGSERIAL PRIMARY KEY,
    order_id        BIGINT NOT NULL REFERENCES sales_order(id) ON DELETE CASCADE,
    product_id      BIGINT NOT NULL REFERENCES product(id),
    qty             INTEGER NOT NULL CHECK (qty > 0),
    unit_price_vnd  BIGINT NOT NULL CHECK (unit_price_vnd >= 0)
);
CREATE INDEX idx_order_item_order ON order_item(order_id);
