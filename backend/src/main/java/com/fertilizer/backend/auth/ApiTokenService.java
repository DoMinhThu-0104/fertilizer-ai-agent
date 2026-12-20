package com.fertilizer.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * SEC-04: Cấp, kiểm tra và thu hồi token ngẫu nhiên (32 byte) do backend quản lý.
 * Cơ sở dữ liệu CHỈ lưu băm SHA-256 hex của token — không bao giờ lưu hoặc ghi log token thô.
 */
@Service
public class ApiTokenService {

    public static final Duration DEFAULT_TTL = Duration.ofHours(8);

    public record IssuedToken(String token, OffsetDateTime expiresAt) {}

    public record TokenAccount(String username, String role, String status, OffsetDateTime lockedUntil) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcClient jdbc;

    public ApiTokenService(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    public IssuedToken issue(String username) {
        return issue(username, DEFAULT_TTL);
    }

    public IssuedToken issue(String username, Duration ttl) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        OffsetDateTime expiresAt = OffsetDateTime.now(ZoneOffset.UTC).plus(ttl);
        jdbc.sql("""
                INSERT INTO api_token (token_hash, username, expires_at)
                VALUES (:h, :u, :e)
                """)
                .param("h", sha256Hex(raw))
                .param("u", AccountService.normalize(username))
                .param("e", expiresAt)
                .update();
        return new IssuedToken(raw, expiresAt);
    }

    /**
     * Chỉ hợp lệ khi: tồn tại băm, chưa thu hồi, chưa hết hạn,
     * tài khoản đang ACTIVE và không bị tạm khóa.
     */
    public Optional<TokenAccount> verify(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > 256) {
            return Optional.empty();
        }
        Optional<TokenAccount> row = jdbc.sql("""
                SELECT u.username, u.role, u.status, u.locked_until
                FROM api_token t
                JOIN app_user u ON u.username = t.username
                WHERE t.token_hash = :h
                  AND t.revoked_at IS NULL
                  AND t.expires_at > now()
                """)
                .param("h", sha256Hex(rawToken))
                .query((rs, i) -> new TokenAccount(
                        rs.getString("username"),
                        rs.getString("role"),
                        rs.getString("status"),
                        rs.getObject("locked_until", OffsetDateTime.class)))
                .optional();
        if (row.isEmpty()) {
            return Optional.empty();
        }
        TokenAccount a = row.get();
        boolean active = "ACTIVE".equals(a.status());
        boolean locked = a.lockedUntil() != null && a.lockedUntil().isAfter(OffsetDateTime.now());
        return (active && !locked) ? row : Optional.empty();
    }

    public boolean revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        return jdbc.sql("""
                UPDATE api_token SET revoked_at = now()
                WHERE token_hash = :h AND revoked_at IS NULL
                """)
                .param("h", sha256Hex(rawToken))
                .update() == 1;
    }

    /** Thu hồi mọi token còn hiệu lực của một tài khoản (đổi mật khẩu / khóa / vô hiệu hóa). */
    public int revokeAllForUser(String username) {
        return jdbc.sql("""
                UPDATE api_token SET revoked_at = now()
                WHERE username = :u AND revoked_at IS NULL
                """)
                .param("u", AccountService.normalize(username))
                .update();
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Thiếu thuật toán SHA-256", e);
        }
    }
}
