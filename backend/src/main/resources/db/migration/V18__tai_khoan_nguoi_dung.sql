-- Tài khoản nhân viên/quản lý đăng nhập giao diện quản trị.
-- Tự đăng ký tạo tài khoản PENDING; chỉ MANAGER mới kích hoạt (ACTIVE).
CREATE TABLE app_user (
    id              BIGSERIAL PRIMARY KEY,
    username        VARCHAR(30)  NOT NULL,
    password_hash   VARCHAR(100) NOT NULL,
    full_name       VARCHAR(100) NOT NULL,
    role            VARCHAR(10)  NOT NULL CHECK (role IN ('STAFF', 'MANAGER')),
    status          VARCHAR(10)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACTIVE', 'DISABLED')),
    failed_attempts INT          NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_login_at   TIMESTAMPTZ
);
CREATE UNIQUE INDEX uq_app_user_username ON app_user (username);
CREATE INDEX idx_app_user_status ON app_user (status);
