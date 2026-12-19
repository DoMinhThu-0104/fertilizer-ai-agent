package com.fertilizer.backend.audit;

import java.time.OffsetDateTime;
import java.util.List;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Nhật ký kiểm soát chỉ ghi thêm. Không ghi nội dung nhạy cảm (số điện thoại, công nợ cụ thể). */
@Service
public class AuditLog {

    public record Entry(long id, OffsetDateTime at, String actor, String action, String subject, String detail) {}

    private final JdbcClient jdbc;

    public AuditLog(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    public void record(String actor, String action, String subject, String detail) {
        jdbc.sql("INSERT INTO audit_log(actor, action, subject, detail) VALUES (:a, :ac, :s, :d)")
                .param("a", actor).param("ac", action).param("s", subject).param("d", detail)
                .update();
    }

    /** Số lần một người gửi đã thực hiện hành động trong N phút gần đây (để giới hạn thử mã). */
    public int countRecent(String actor, String action, int minutes) {
        return jdbc.sql("""
                SELECT count(*) FROM audit_log
                WHERE actor = :a AND action = :ac AND created_at > now() - make_interval(mins => :m)
                """)
                .param("a", actor).param("ac", action).param("m", minutes)
                .query(Integer.class).single();
    }

    public List<Entry> latest(int limit) {
        return jdbc.sql("SELECT id, created_at, actor, action, subject, detail FROM audit_log ORDER BY id DESC LIMIT :n")
                .param("n", Math.min(Math.max(limit, 1), 200))
                .query((rs, i) -> new Entry(rs.getLong("id"), rs.getObject("created_at", OffsetDateTime.class),
                        rs.getString("actor"), rs.getString("action"), rs.getString("subject"), rs.getString("detail")))
                .list();
    }
}
