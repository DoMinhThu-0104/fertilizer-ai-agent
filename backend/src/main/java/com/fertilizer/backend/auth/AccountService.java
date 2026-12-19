package com.fertilizer.backend.auth;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fertilizer.backend.audit.AuditLog;

/** Tài khoản người dùng giao diện quản trị: đăng ký, kích hoạt, khóa tạm khi nhập sai, đổi mật khẩu. */
@Service
public class AccountService {

    public static final int MAX_FAILURES = 5;
    public static final int LOCK_MINUTES = 15;

    public record Account(long id, String username, String passwordHash, String fullName, String role,
                          String status, OffsetDateTime lockedUntil) {}

    public record Summary(long id, String username, String fullName, String role, String status, OffsetDateTime createdAt) {}

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final AuditLog audit;

    public AccountService(DataSource dataSource, PasswordEncoder encoder, AuditLog audit) {
        this.jdbc = JdbcClient.create(dataSource);
        this.encoder = encoder;
        this.audit = audit;
    }

    public static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    /** Ít nhất 10 ký tự, có chữ và số. */
    public static boolean strongPassword(String p) {
        return p != null && p.length() >= 10 && p.length() <= 72
                && p.chars().anyMatch(Character::isLetter) && p.chars().anyMatch(Character::isDigit);
    }

    public Optional<Account> find(String username) {
        return jdbc.sql("""
                SELECT id, username, password_hash, full_name, role, status, locked_until
                FROM app_user WHERE username = :u
                """)
                .param("u", normalize(username))
                .query((rs, i) -> new Account(rs.getLong("id"), rs.getString("username"), rs.getString("password_hash"),
                        rs.getString("full_name"), rs.getString("role"), rs.getString("status"),
                        rs.getObject("locked_until", OffsetDateTime.class)))
                .optional();
    }

    /** Tự đăng ký: luôn là STAFF, trạng thái PENDING cho đến khi quản lý duyệt. */
    public long register(String username, String rawPassword, String fullName) {
        long id = insert(username, rawPassword, fullName, "STAFF", "PENDING");
        audit.record(normalize(username), "REGISTER", "user:" + id, null);
        return id;
    }

    private long insert(String username, String rawPassword, String fullName, String role, String status) {
        String u = normalize(username);
        Long id = jdbc.sql("""
                INSERT INTO app_user (username, password_hash, full_name, role, status)
                VALUES (:u, :h, :n, :r, :s) ON CONFLICT (username) DO NOTHING RETURNING id
                """)
                .param("u", u).param("h", encoder.encode(rawPassword)).param("n", fullName.trim())
                .param("r", role).param("s", status)
                .query(Long.class).optional().orElse(null);
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tên đăng nhập đã tồn tại");
        }
        return id;
    }

    /** Dùng khi khởi động để tạo tài khoản mặc định; bỏ qua nếu đã có. */
    public void ensureActive(String username, String rawPassword, String fullName, String role) {
        if (find(username).isEmpty()) {
            try {
                insert(username, rawPassword, fullName, role, "ACTIVE");
            } catch (ResponseStatusException ignored) {
                // tiến trình khác vừa tạo
            }
        }
    }

    public void recordFailure(String username) {
        jdbc.sql("""
                UPDATE app_user SET
                  locked_until = CASE WHEN failed_attempts + 1 >= :max THEN now() + make_interval(mins => :mins) ELSE locked_until END,
                  failed_attempts = CASE WHEN failed_attempts + 1 >= :max THEN 0 ELSE failed_attempts + 1 END
                WHERE username = :u
                """)
                .param("max", MAX_FAILURES).param("mins", LOCK_MINUTES).param("u", normalize(username)).update();
    }

    public void recordSuccess(String username) {
        jdbc.sql("UPDATE app_user SET failed_attempts = 0, locked_until = NULL, last_login_at = now() WHERE username = :u")
                .param("u", normalize(username)).update();
    }

    public List<Summary> listByStatus(String status) {
        return jdbc.sql("""
                SELECT id, username, full_name, role, status, created_at FROM app_user
                WHERE status = :s ORDER BY created_at
                """)
                .param("s", status)
                .query((rs, i) -> new Summary(rs.getLong("id"), rs.getString("username"), rs.getString("full_name"),
                        rs.getString("role"), rs.getString("status"), rs.getObject("created_at", OffsetDateTime.class)))
                .list();
    }

    /** @return false nếu tài khoản không ở trạng thái PENDING (không duyệt hai lần). */
    public boolean decide(long id, boolean approve, String by) {
        int n = jdbc.sql("UPDATE app_user SET status = :s WHERE id = :id AND status = 'PENDING'")
                .param("s", approve ? "ACTIVE" : "DISABLED").param("id", id).update();
        if (n == 1) {
            audit.record(by, approve ? "USER_APPROVED" : "USER_REJECTED", "user:" + id, null);
        }
        return n == 1;
    }

    public boolean changePassword(String username, String oldPassword, String newPassword) {
        Optional<Account> a = find(username);
        if (a.isEmpty() || !encoder.matches(oldPassword, a.get().passwordHash())) {
            return false;
        }
        jdbc.sql("UPDATE app_user SET password_hash = :h WHERE id = :id")
                .param("h", encoder.encode(newPassword)).param("id", a.get().id()).update();
        audit.record(a.get().username(), "PASSWORD_CHANGED", "user:" + a.get().id(), null);
        return true;
    }
}
