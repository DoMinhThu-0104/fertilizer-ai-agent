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

    /** Lý do khi nhân viên chủ động tiếp nhận một hội thoại AI đang trả lời. */
    public static final String STAFF_TAKEOVER = "NV_TIEP_NHAN";

    public static final Set<String> REASONS =
            Set.of("KHACH_YEU_CAU", "GIAM_GIA", "HUY_DON", "HOAN_TIEN", "KHIEU_NAI", "KHAC", BOT_DISABLED, STAFF_TAKEOVER);

    private static final Set<String> APPROVAL_KINDS = Set.of("GIAM_GIA", "HUY_DON", "HOAN_TIEN");

    public record HandoffItem(long id, String pageId, String senderId, String reason,
                              OffsetDateTime handoffAt, OffsetDateTime lastMessageAt) {}

    /** replyStatus chỉ có ở tin khách (IN): PENDING, PROCESSING, DONE, FAILED, EXPIRED. */
    public record MessageItem(String direction, String body, OffsetDateTime sentAt, String replyStatus) {}

    /** Một dòng trong hộp thư: hội thoại, tin cuối, tên khách nếu đã liên kết, số tin bot trả lời lỗi. */
    public record ConversationItem(long id, String senderId, String status, String handoffReason,
                                   OffsetDateTime lastMessageAt, String lastDirection, String lastBody,
                                   String customerName, int failedReplies, int pendingReplies) {}

    public record ReplyTarget(long id, String pageId, String senderId, String status) {}

    /** returned: hội thoại vừa về AI; notified: đã nhắn khách báo bot tiếp tục hỗ trợ. */
    public record ReturnResult(boolean returned, boolean notified) {}

    /** Câu nhắn khách khi nhân viên trả hội thoại về cho bot (cố định, không qua LLM). */
    public static final String BACK_TO_AI_NOTICE =
            "Trợ lý AI của đại lý sẽ tiếp tục hỗ trợ anh/chị. Khi cần gặp nhân viên, anh/chị cứ nhắn \"gặp nhân viên\" nhé.";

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

    /**
     * Nhân viên trả hội thoại về cho bot, ghi nhật ký, và nếu được chọn thì nhắn khách một câu cố định.
     * Không gửi được tin (cửa sổ 24 giờ, chưa có token) thì hội thoại vẫn về AI; nhật ký ghi notice_failed.
     */
    public ReturnResult returnToAi(long conversationId, String staffUsername, boolean notifyCustomer) {
        Optional<ReplyTarget> target = findById(conversationId);
        if (target.isEmpty() || !toAi(conversationId)) {
            return new ReturnResult(false, false);
        }
        boolean notified = false;
        if (notifyCustomer) {
            ReplyTarget t = target.get();
            try {
                String mid = sender.send(t.senderId(), BACK_TO_AI_NOTICE);
                String storedMid = (mid == null || mid.isBlank()) ? "staff-" + UUID.randomUUID() : mid;
                messages.saveOutgoing(t.pageId(), t.senderId(), storedMid, BACK_TO_AI_NOTICE);
                notified = true;
            } catch (MessengerException e) {
                notified = false;
            }
        }
        String detail = notifyCustomer ? (notified ? "notice_sent" : "notice_failed") : null;
        audit.record(staffUsername, "HANDOFF_RETURN_AI", "conversation:" + conversationId, detail);
        return new ReturnResult(true, notified);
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

    /** Hộp thư: mọi hội thoại (AI và nhân viên), mới nhất trước. */
    public List<ConversationItem> conversations(int limit) {
        return jdbc.sql("""
                SELECT c.id, c.sender_id, c.status, c.handoff_reason, c.last_message_at,
                       lm.direction AS last_direction, lm.body AS last_body, cu.display_name,
                       (SELECT count(*) FROM message f WHERE f.conversation_id = c.id
                            AND f.reply_status IN ('FAILED', 'EXPIRED')) AS failed,
                       (SELECT count(*) FROM message p WHERE p.conversation_id = c.id
                            AND p.reply_status IN ('PENDING', 'PROCESSING')) AS pending
                FROM conversation c
                LEFT JOIN LATERAL (
                    SELECT direction, body FROM message m WHERE m.conversation_id = c.id
                    ORDER BY m.id DESC LIMIT 1) lm ON true
                LEFT JOIN customer_link cl ON cl.page_id = c.page_id AND cl.sender_id = c.sender_id
                LEFT JOIN customer cu ON cu.id = cl.customer_id
                ORDER BY c.last_message_at DESC
                LIMIT :limit
                """)
                .param("limit", Math.max(1, Math.min(limit, 200)))
                .query((rs, i) -> new ConversationItem(
                        rs.getLong("id"),
                        rs.getString("sender_id"),
                        rs.getString("status"),
                        rs.getString("handoff_reason"),
                        rs.getObject("last_message_at", OffsetDateTime.class),
                        rs.getString("last_direction"),
                        preview(rs.getString("last_body")),
                        rs.getString("display_name"),
                        rs.getInt("failed"),
                        rs.getInt("pending")))
                .list();
    }

    private static String preview(String body) {
        if (body == null) {
            return null;
        }
        String one = body.replaceAll("\\s+", " ").strip();
        return one.length() <= 120 ? one : one.substring(0, 117) + "...";
    }

    /** Nhân viên chủ động tiếp nhận hội thoại AI đang trả lời: AI ngừng trả lời hội thoại này. */
    public boolean takeOver(long conversationId, String staffUsername) {
        boolean changed = jdbc.sql("""
                UPDATE conversation
                SET status = 'NGUOI', handoff_reason = :reason, handoff_at = now()
                WHERE id = :id AND status = 'AI'
                """)
                .param("reason", STAFF_TAKEOVER)
                .param("id", conversationId)
                .update() == 1;
        if (changed) {
            audit.record(staffUsername, "HANDOFF_TAKEOVER", "conversation:" + conversationId, null);
        }
        return changed;
    }

    /**
     * Cho bot thử trả lời lại các tin bị lỗi (FAILED) trong 20 giờ gần đây, ví dụ sau khi sửa khóa API.
     * Tin quá cũ giữ nguyên vì Meta không cho nhắn lại ngoài cửa sổ 24 giờ.
     *
     * @return số tin đưa lại vào hàng đợi
     */
    public int retryFailed(long conversationId, String staffUsername) {
        int n = jdbc.sql("""
                UPDATE message
                SET reply_status = 'PENDING', reply_attempts = 0, reply_error = NULL, reply_next_at = now()
                WHERE conversation_id = :id AND direction = 'IN' AND reply_status = 'FAILED'
                  AND sent_at >= now() - interval '20 hours'
                """)
                .param("id", conversationId)
                .update();
        if (n > 0) {
            audit.record(staffUsername, "REPLY_RETRY", "conversation:" + conversationId, String.valueOf(n));
        }
        return n;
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
                    MessageStore.FAILED_PREFIX + " " + clean);
            audit.record(staffUsername, "HANDOFF_REPLY_FAILED", "conversation:" + conversationId, null);
            throw e;
        }
    }

    /** Tối đa 50 tin gần nhất, cũ trước, để nhân viên đọc ngữ cảnh. */
    public List<MessageItem> history(long conversationId) {
        List<MessageItem> items = new ArrayList<>(jdbc.sql("""
                SELECT direction, body, sent_at, reply_status FROM message
                WHERE conversation_id = :id ORDER BY sent_at DESC, id DESC LIMIT 50
                """)
                .param("id", conversationId)
                .query((rs, i) -> new MessageItem(
                        rs.getString("direction"),
                        rs.getString("body"),
                        rs.getObject("sent_at", OffsetDateTime.class),
                        rs.getString("reply_status")))
                .list());
        Collections.reverse(items);
        return items;
    }
}
