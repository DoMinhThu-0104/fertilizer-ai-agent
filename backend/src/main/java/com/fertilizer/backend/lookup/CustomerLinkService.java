package com.fertilizer.backend.lookup;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.fertilizer.backend.audit.AuditLog;

/**
 * PSID của Messenger không chứng minh danh tính. Nhân viên cấp mã dùng một lần cho khách đã xác minh
 * ngoài kênh; khách nhắn mã đó thì PSID được gắn với hồ sơ khách.
 */
@Service
public class CustomerLinkService {

    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    static final int CODE_LENGTH = 8;
    static final int MAX_FAILS_PER_15_MIN = 5;
    static final int TTL_MINUTES = 15;

    private final JdbcClient jdbc;
    private final AuditLog audit;
    private final SecureRandom random = new SecureRandom();

    public CustomerLinkService(DataSource dataSource, AuditLog audit) {
        this.jdbc = JdbcClient.create(dataSource);
        this.audit = audit;
    }

    /** Nhân viên tạo mã cho khách. Mã chỉ được trả về một lần, trong DB chỉ có băm. */
    public String issueCode(long customerId, String staff) {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        String code = sb.toString();
        jdbc.sql("""
                INSERT INTO link_code(code_hash, customer_id, expires_at)
                VALUES (:h, :c, now() + make_interval(mins => :ttl))
                """)
                .param("h", hash(code)).param("c", customerId).param("ttl", TTL_MINUTES)
                .update();
        audit.record(staff, "LINK_CODE_ISSUED", "customer:" + customerId, null);
        return code;
    }

    public enum Result { LINKED, INVALID, LOCKED }

    public Result redeem(String pageId, String senderId, String rawCode) {
        String actor = pageId + ":" + senderId;
        if (audit.countRecent(actor, "LINK_FAIL", 15) >= MAX_FAILS_PER_15_MIN) {
            audit.record(actor, "LINK_LOCKED", null, null);
            return Result.LOCKED;
        }
        String code = normalize(rawCode);
        Optional<Long> customer = code == null ? Optional.empty() : jdbc.sql("""
                UPDATE link_code SET used_at = now()
                WHERE code_hash = :h AND used_at IS NULL AND expires_at > now()
                RETURNING customer_id
                """)
                .param("h", hash(code)).query(Long.class).optional();
        if (customer.isEmpty()) {
            audit.record(actor, "LINK_FAIL", null, null);
            return Result.INVALID;
        }
        jdbc.sql("""
                INSERT INTO customer_link(customer_id, page_id, sender_id) VALUES (:c, :p, :s)
                ON CONFLICT (page_id, sender_id) DO UPDATE SET customer_id = EXCLUDED.customer_id, linked_at = now()
                """)
                .param("c", customer.get()).param("p", pageId).param("s", senderId)
                .update();
        audit.record(actor, "LINKED", "customer:" + customer.get(), null);
        return Result.LINKED;
    }

    static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim().toUpperCase().replace("-", "").replace(" ", "");
        if (s.length() != CODE_LENGTH) {
            return null;
        }
        for (char ch : s.toCharArray()) {
            if (ALPHABET.indexOf(ch) < 0) {
                return null;
            }
        }
        return s;
    }

    static String hash(String code) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
