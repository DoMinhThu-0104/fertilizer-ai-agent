-- SEC-02: yêu cầu cần người có quyền duyệt (giảm giá, hủy đơn, hoàn tiền).
CREATE TABLE approval_request (
    id               BIGSERIAL PRIMARY KEY,
    conversation_id  BIGINT REFERENCES conversation(id),
    kind             TEXT NOT NULL CHECK (kind IN ('GIAM_GIA','HUY_DON','HOAN_TIEN')),
    status           TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    requested_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    decided_by       TEXT,
    decided_at       TIMESTAMPTZ,
    note             TEXT
);
CREATE INDEX idx_approval_status ON approval_request(status, requested_at);
