-- A-07: nhật ký kiểm soát, chỉ ghi thêm.
CREATE TABLE audit_log (
    id        BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    actor     TEXT NOT NULL,
    action    TEXT NOT NULL,
    subject   TEXT,
    detail    TEXT
);
CREATE INDEX idx_audit_actor_action ON audit_log(actor, action, created_at DESC);
