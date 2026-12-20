package com.fertilizer.backend.chat;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.fertilizer.backend.audit.AuditLog;

/** Chuyển hội thoại giữa AI và nhân viên, và gửi phản hồi của nhân viên qua Messenger (CHAT-01). */
@Service
public class HandoffService {

    /** Lý do hội thoại chuyển sang nhân viên khi quản lý tắt bot (FE-08). */
    public static final String BOT_DISABLED = "BOT_TAT";

    public static final Set<String> REASONS =
            Set.of("KHACH_YEU_CAU", "GIAM_GIA", "HUY_DON", "HOAN_TIEN", "KHIEU_NAI", "KHAC", BOT_DISABLED);

    private static final Set<String> APPROVAL_KINDS = Set.of("GIAM_GIA", "HUY_DON", "HOAN_TIEN");

    public record HandoffItem(long id, String pageId, String senderId, String reason,
                              OffsetDateTime handoffAt, OffsetDateTime lastMessageAt) {}

    public record MessageItem(String direction, String body, OffsetDateTime sentAt) {}

    public record ReplyTarget(long id, String pageId, String senderId, String status) {}

    private final JdbcClient jdbc;
    private final MessengerSender sender;
    private final MessageStore messages;
    private final AuditLog audit;

    public HandoffService(DataSource dataSource, MessengerSender sender, MessageStore messages, AuditLog audit) {
        this.jdbc = JdbcClient.create(dataSource);
        this.sender = sender;
        this.messages = messages;
        this.audit = audit;
    }

    /** Lý do lạ (do AI tự bịa) thì quy về KHAC. */
    public static String normalizeReason(String reason) {
        return reason != null && REASONS.contains(reason) ? reason : "KHAC";
    }

    /** @return true nếu vừa chuyển từ AI sang NGUOI; false nếu đã ở NGUOI hoặc không có hội thoại */
    public boolean toHuman(String pageId, String senderId, String reason) {
        String normalized = normalizeReason(reason);
        boolean changed = jdbc.sql("""
                UPDATE conversation
                SET status = 'NGUOI', handoff_reason = :reason, handoff_at = now()
                WHERE page_id = :page AND sender_id = :sender AND status = 'AI'
                """)
                .param("reason", normalized)
                .param("page", pageId)
                .param("sender", senderId)
                .update() == 1;
        if (changed && APPROVAL_KINDS.contains(normalized)) {
            // Yêu cầu vượt quyền: tạo phiếu chờ người có quyền duyệt.
            jdbc.sql("""
                    INSERT INTO approval_request(conversation_id, kind)
                    SELECT id, :kind FROM conversation WHERE page_id = :page AND sender_id = :sender
                    """)
                    .param("kind", normalized).param("page", pageId).param("sender", senderId).update();
        }
        return changed;
    }

    /** @return true nếu vừa trả từ NGUOI về AI */
    public boolean toAi(long conversationId) {
        return jdbc.sql("""
                UPDATE conversation
                SET status = 'AI', handoff_reason = NULL, handoff_at = NULL
                WHERE id = :id AND status = 'NGUOI'
                """)
                .param("id", conversationId)
                .update() == 1;
    }

    /** Hội thoại đang chờ nhân viên, cũ nhất trước. */
    public List<HandoffItem> waiting() {
        return jdbc.sql("""
                SELECT id, page_id, sender_id, handoff_reason, handoff_at, last_message_at
                FROM conversation WHERE status = 'NGUOI' ORDER BY handoff_at
                """)
                .query((rs, i) -> new HandoffItem(
                        rs.getLong("id"),
                        rs.getString("page_id"),
                        rs.getString("sender_id"),
                        rs.getString("handoff_reason"),
                        rs.getObject("handoff_at", OffsetDateTime.class),
                        rs.getObject("last_message_at", OffsetDateTime.class)))
                .list();
    }

    /** Tìm hội thoại theo mã để nhân viên gửi trả lời. */
    public Optional<ReplyTarget> findById(long conversationId) {
        return jdbc.sql("SELECT id, page_id, sender_id, status FROM conversation WHERE id = :id")
                .param("id", conversationId)
                .query((rs, i) -> new ReplyTarget(
                        rs.getLong("id"),
                        rs.getString("page_id"),
                        rs.getString("sender_id"),
                        rs.getString("status")))
                .optional();
    }

    /**
     * CHAT-01: Nhân viên trả lời trực tiếp khách qua Messenger và lưu lại vào hội thoại.
     * Lưu cả khi Messenger báo lỗi cửa sổ 24h với tiền tố [LOI_GUI] để không làm mất nội dung nhân viên gõ.
     */
    public String replyAsStaff(long conversationId, String text, String staffUsername) {
        ReplyTarget target = findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hội thoại"));
        String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Nội dung trả lời không được để trống");
        }
        try {
            String mid = sender.send(target.senderId(), clean);
            String storedMid = (mid == null || mid.isBlank()) ? "staff-" + UUID.randomUUID() : mid;
            messages.saveOutgoing(target.pageId(), target.senderId(), storedMid, clean);
            audit.record(staffUsername, "HANDOFF_REPLY", "conversation:" + conversationId, null);
            return storedMid;
        } catch (MessengerException e) {
            messages.saveOutgoing(target.pageId(), target.senderId(), "staff-err-" + UUID.randomUUID(),
                    "[Gửi Messenger thất bại] " + clean);
            audit.record(staffUsername, "HANDOFF_REPLY_FAILED", "conversation:" + conversationId, null);
            throw e;
        }
    }

    /** Tối đa 50 tin gần nhất, cũ trước, để nhân viên đọc ngữ cảnh. */
    public List<MessageItem> history(long conversationId) {
        List<MessageItem> items = new ArrayList<>(jdbc.sql("""
                SELECT direction, body, sent_at FROM message
                WHERE conversation_id = :id ORDER BY sent_at DESC, id DESC LIMIT 50
                """)
                .param("id", conversationId)
                .query((rs, i) -> new MessageItem(
                        rs.getString("direction"),
                        rs.getString("body"),
                        rs.getObject("sent_at", OffsetDateTime.class)))
                .list());
        Collections.reverse(items);
        return items;
    }
}
