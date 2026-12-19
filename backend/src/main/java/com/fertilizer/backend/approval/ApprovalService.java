package com.fertilizer.backend.approval;

import java.time.OffsetDateTime;
import java.util.List;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.fertilizer.backend.audit.AuditLog;

/** Duyệt yêu cầu vượt quyền AI. AI chỉ tạo yêu cầu; quyết định luôn do người có vai MANAGER. */
@Service
public class ApprovalService {

    public record Item(long id, Long conversationId, String kind, String status,
                       OffsetDateTime requestedAt, String decidedBy, OffsetDateTime decidedAt, String note) {}

    private final JdbcClient jdbc;
    private final AuditLog audit;

    public ApprovalService(DataSource dataSource, AuditLog audit) {
        this.jdbc = JdbcClient.create(dataSource);
        this.audit = audit;
    }

    public List<Item> pending() {
        return jdbc.sql("""
                SELECT id, conversation_id, kind, status, requested_at, decided_by, decided_at, note
                FROM approval_request WHERE status = 'PENDING' ORDER BY requested_at
                """)
                .query((rs, i) -> new Item(rs.getLong("id"), (Long) rs.getObject("conversation_id"),
                        rs.getString("kind"), rs.getString("status"),
                        rs.getObject("requested_at", OffsetDateTime.class), rs.getString("decided_by"),
                        rs.getObject("decided_at", OffsetDateTime.class), rs.getString("note")))
                .list();
    }

    /** @return false nếu yêu cầu không tồn tại hoặc đã được quyết định (không quyết định hai lần) */
    public boolean decide(long id, boolean approve, String by, String note) {
        int n = jdbc.sql("""
                UPDATE approval_request
                SET status = :s, decided_by = :by, decided_at = now(), note = :note
                WHERE id = :id AND status = 'PENDING'
                """)
                .param("s", approve ? "APPROVED" : "REJECTED").param("by", by)
                .param("note", note == null ? null : note.substring(0, Math.min(note.length(), 500)))
                .param("id", id).update();
        if (n == 1) {
            audit.record(by, approve ? "APPROVED" : "REJECTED", "approval:" + id, null);
        }
        return n == 1;
    }
}
