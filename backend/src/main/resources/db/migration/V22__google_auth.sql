-- AUTH-01: Hỗ trợ đăng nhập bằng Google Identity Services (chỉ liên kết email đã xác minh).
-- Tài khoản Google mới luôn ở trạng thái PENDING vai STAFF để quản lý duyệt.
ALTER TABLE app_user
    ADD COLUMN IF NOT EXISTS email         VARCHAR(255),
    ADD COLUMN IF NOT EXISTS auth_provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL',
    ADD COLUMN IF NOT EXISTS google_sub    VARCHAR(128);

CREATE UNIQUE INDEX IF NOT EXISTS uq_app_user_email
    ON app_user (LOWER(email)) WHERE email IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_app_user_google_sub
    ON app_user (google_sub) WHERE google_sub IS NOT NULL;
