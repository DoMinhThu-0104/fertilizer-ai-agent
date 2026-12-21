package com.fertilizer.backend.chat;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fertilizer.backend.llm.LlmClient;

/** Lưu tin nhắn vào hội thoại tương ứng (tạo hội thoại nếu khách nhắn lần đầu). */
@Service
public class MessageStore {

    private final JdbcClient jdbc;

    public MessageStore(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    /**
     * Lưu tin khách gửi đến.
     *
     * @return true nếu là tin mới, false nếu mid đã có (Facebook gửi lại cùng một tin)
     */
    @Transactional
    public boolean saveIncoming(MessengerEvent event) {
        Long conversationId = jdbc.sql("""
                INSERT INTO conversation (page_id, sender_id) VALUES (:page, :sender)
                ON CONFLICT (page_id, sender_id) DO UPDATE SET last_message_at = now()
                RETURNING id
                """)
                .param("page", event.pageId())
                .param("sender", event.senderId())
                .query(Long.class)
                .single();

        int inserted = jdbc.sql("""
                INSERT INTO message (conversation_id, direction, external_id, body, sent_at,
                                     reply_status, reply_next_at)
                VALUES (:conv, 'IN', :mid, :body, :sentAt, 'PENDING', now())
                ON CONFLICT (external_id) DO NOTHING
                """)
                .param("conv", conversationId)
                .param("mid", event.mid())
                .param("body", event.text())
                .param("sentAt", OffsetDateTime.ofInstant(event.sentAt(), ZoneOffset.UTC))
                .update();
        return inserted == 1;
    }

    /** Lưu tin hệ thống gửi cho khách (direction OUT) vào đúng hội thoại. */
    @Transactional
    public void saveOutgoing(String pageId, String senderId, String mid, String text) {
        jdbc.sql("""
                INSERT INTO message (conversation_id, direction, external_id, body, sent_at)
                SELECT c.id, 'OUT', :mid, :body, now()
                FROM conversation c
                WHERE c.page_id = :page AND c.sender_id = :sender
                ON CONFLICT (external_id) DO NOTHING
                """)
                .param("page", pageId)
                .param("sender", senderId)
                .param("mid", mid)
                .param("body", text)
                .update();
        jdbc.sql("UPDATE conversation SET last_message_at = now() WHERE page_id = :page AND sender_id = :sender")
                .param("page", pageId)
                .param("sender", senderId)
                .update();
    }

    /** Hội thoại đang do nhân viên xử lý (status = NGUOI) thì AI không trả lời. */
    public boolean isHandedToHuman(String pageId, String senderId) {
        return jdbc.sql("SELECT status FROM conversation WHERE page_id = :page AND sender_id = :sender")
                .param("page", pageId)
                .param("sender", senderId)
                .query(String.class)
                .optional()
                .map("NGUOI"::equals)
                .orElse(false);
    }

    /** Tiền tố của tin nhân viên gõ nhưng Messenger không gửi được (khách chưa nhận). */
    static final String FAILED_PREFIX = "[Gửi Messenger thất bại]";

    /**
     * Các tin trước tin {@code currentMid} trong cùng hội thoại, cũ trước, để AI hiểu ngữ cảnh.
     * Tin bot đã gửi luôn được tính (kể cả khi gửi sau lúc tin hiện tại đến).
     * Chỉ lấy tin trong {@code maxAgeHours} giờ gần đây, tối đa {@code limit} tin; bỏ tin gửi lỗi.
     */
    public List<LlmClient.Turn> recentTurns(String pageId, String senderId, String currentMid,
                                            int limit, int maxAgeHours) {
        List<LlmClient.Turn> turns = new ArrayList<>(jdbc.sql("""
                SELECT m.direction, m.body FROM message m
                JOIN conversation c ON c.id = m.conversation_id
                WHERE c.page_id = :page AND c.sender_id = :sender
                  AND m.sent_at >= now() - make_interval(hours => :hours)
                  AND m.external_id IS DISTINCT FROM :mid
                  -- tin khách đến sau tin đang xử lý thì chưa tính; tin đã gửi cho khách thì luôn tính
                  AND (m.direction = 'OUT'
                       OR m.id < COALESCE((SELECT id FROM message WHERE external_id = :mid), 9223372036854775807))
                  AND m.body NOT LIKE :failed
                ORDER BY m.id DESC
                LIMIT :limit
                """)
                .param("page", pageId)
                .param("sender", senderId)
                .param("hours", maxAgeHours)
                .param("mid", currentMid)
                .param("failed", FAILED_PREFIX + "%")
                .param("limit", limit)
                .query((rs, i) -> new LlmClient.Turn(
                        "IN".equals(rs.getString("direction")) ? "user" : "assistant",
                        rs.getString("body")))
                .list());
        Collections.reverse(turns);
        return turns;
    }
}
