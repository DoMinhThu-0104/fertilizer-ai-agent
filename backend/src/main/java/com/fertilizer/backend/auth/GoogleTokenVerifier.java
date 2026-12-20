package com.fertilizer.backend.auth;

import java.util.Optional;

/** Xác thực Google ID token phía máy chủ (AUTH-01). Tách interface để kiểm thử không cần mạng. */
public interface GoogleTokenVerifier {

    record GoogleIdentity(String sub, String email, String fullName, boolean emailVerified) {}

    /** @return true nếu đã cấu hình GOOGLE_CLIENT_ID ở backend. */
    boolean isConfigured();

    /** @return danh tính đã xác minh hoặc rỗng nếu token không hợp lệ / sai aud / chưa xác minh email. */
    Optional<GoogleIdentity> verify(String idToken);
}
