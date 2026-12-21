package com.fertilizer.backend.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Cần PostgreSQL đang chạy. Dùng id ngẫu nhiên nên không cần dọn dữ liệu. */
@SpringBootTest
class HandoffServiceTest {

    @Autowired HandoffService handoff;
    @Autowired MessageStore store;
    @Autowired DataSource dataSource;

    private long conversationId(String page, String sender) {
        return JdbcClient.create(dataSource)
                .sql("SELECT id FROM conversation WHERE page_id = :p AND sender_id = :s")
                .param("p", page).param("s", sender).query(Long.class).single();
    }

    private void incoming(String page, String sender, String text, Instant at) {
        store.saveIncoming(new MessengerEvent(page, sender, "mid." + UUID.randomUUID(), text, at));
    }

    @Test
    void toHumanThenBackToAi() {
        String page = "P-" + UUID.randomUUID();
        String sender = "U-" + UUID.randomUUID();
        incoming(page, sender, "Xin chào", Instant.now());
        long id = conversationId(page, sender);

        assertFalse(store.isHandedToHuman(page, sender));
        assertTrue(handoff.toHuman(page, sender, "GIAM_GIA"));
        assertFalse(handoff.toHuman(page, sender, "GIAM_GIA")); // đã ở NGUOI rồi
        assertTrue(store.isHandedToHuman(page, sender));
        assertTrue(handoff.waiting().stream().anyMatch(h -> h.id() == id && "GIAM_GIA".equals(h.reason())));

        assertTrue(handoff.toAi(id));
        assertFalse(store.isHandedToHuman(page, sender));
        assertFalse(handoff.toAi(id)); // đã ở AI rồi
        assertTrue(handoff.waiting().stream().noneMatch(h -> h.id() == id));
    }

    @Test
    void unknownReasonIsStoredAsKhac() {
        String page = "P-" + UUID.randomUUID();
        String sender = "U-" + UUID.randomUUID();
        incoming(page, sender, "Xin chào", Instant.now());
        long id = conversationId(page, sender);

        handoff.toHuman(page, sender, "ly do la");

        assertTrue(handoff.waiting().stream().anyMatch(h -> h.id() == id && "KHAC".equals(h.reason())));
    }

    @Test
    void historyIsOldestFirst() {
        String page = "P-" + UUID.randomUUID();
        String sender = "U-" + UUID.randomUUID();
        Instant now = Instant.now();
        incoming(page, sender, "tin 1", now);
        incoming(page, sender, "tin 2", now.plusSeconds(1));

        var history = handoff.history(conversationId(page, sender));

        assertEquals(2, history.size());
        assertEquals("tin 1", history.get(0).body());
        assertEquals("tin 2", history.get(1).body());
    }

    @Test
    void toHumanWithoutConversationChangesNothing() {
        assertFalse(handoff.toHuman("P-khong-co", "U-khong-co", "KHAC"));
    }

    @Test
    void staffCanTakeOverAnAiConversationAndSeeItInTheInbox() {
        String page = "P-" + UUID.randomUUID();
        String sender = "U-" + UUID.randomUUID();
        incoming(page, sender, "Cho mình hỏi về phân hữu cơ", Instant.now());
        long id = conversationId(page, sender);

        var row = handoff.conversations(200).stream().filter(c -> c.id() == id).findFirst().orElseThrow();
        assertEquals("AI", row.status());
        assertEquals("IN", row.lastDirection());
        assertEquals("Cho mình hỏi về phân hữu cơ", row.lastBody());
        assertEquals(1, row.pendingReplies());

        assertTrue(handoff.takeOver(id, "staff"));
        assertFalse(handoff.takeOver(id, "staff")); // đã do nhân viên xử lý
        assertTrue(store.isHandedToHuman(page, sender));
        assertTrue(handoff.waiting().stream().anyMatch(h -> h.id() == id && HandoffService.STAFF_TAKEOVER.equals(h.reason())));
    }

    @Test
    void retryPutsRecentFailedRepliesBackInTheQueue() {
        String page = "P-" + UUID.randomUUID();
        String sender = "U-" + UUID.randomUUID();
        incoming(page, sender, "Tin lỗi", Instant.now());
        incoming(page, sender, "Tin cũ lỗi", Instant.now().minusSeconds(30 * 3600));
        long id = conversationId(page, sender);
        JdbcClient.create(dataSource).sql("UPDATE message SET reply_status = 'FAILED', reply_attempts = 5 WHERE conversation_id = :id")
                .param("id", id).update();

        assertEquals(1, handoff.retryFailed(id, "staff"));
        assertEquals(1, JdbcClient.create(dataSource)
                .sql("SELECT count(*) FROM message WHERE conversation_id = :id AND reply_status = 'PENDING' AND reply_attempts = 0")
                .param("id", id).query(Integer.class).single());
    }
}
