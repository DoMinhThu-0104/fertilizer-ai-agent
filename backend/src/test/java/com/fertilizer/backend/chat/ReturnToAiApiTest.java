package com.fertilizer.backend.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Trả hội thoại về bot: ghi nhật ký, tuỳ chọn nhắn khách. MessengerSender là đối tượng giả. Mỗi test tự hoàn tác. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "nv-tra-ve", roles = "STAFF")
class ReturnToAiApiTest {

    @Autowired MockMvc mvc;
    @Autowired DataSource dataSource;
    @Autowired MessageStore store;
    @Autowired HandoffService handoff;
    @MockitoBean MessengerSender sender;

    JdbcClient jdbc;
    String page;
    String psid;
    long id;

    @BeforeEach
    void seed() {
        jdbc = JdbcClient.create(dataSource);
        String tag = Long.toString(System.nanoTime());
        page = "page-" + tag;
        psid = "user-" + tag;
        store.saveIncoming(new MessengerEvent(page, psid, "mid.in." + tag, "Cho em gặp nhân viên", Instant.now()));
        id = jdbc.sql("SELECT id FROM conversation WHERE page_id = :p").param("p", page).query(Long.class).single();
        handoff.toHuman(page, psid, "KHACH_YEU_CAU");
    }

    private String statusOf() {
        return jdbc.sql("SELECT status FROM conversation WHERE id = :id").param("id", id).query(String.class).single();
    }

    private List<String[]> audits() {
        return jdbc.sql("SELECT actor, detail FROM audit_log WHERE action = 'HANDOFF_RETURN_AI' AND subject = :s")
                .param("s", "conversation:" + id)
                .query((rs, i) -> new String[] {rs.getString("actor"), rs.getString("detail")}).list();
    }

    private int outgoing(String body) {
        return jdbc.sql("SELECT count(*) FROM message WHERE conversation_id = :id AND direction = 'OUT' AND body = :b")
                .param("id", id).param("b", body).query(Integer.class).single();
    }

    @Test
    void withoutBodyReturnsToAiAndWritesAuditButSendsNothing() throws Exception {
        mvc.perform(post("/api/handoffs/" + id + "/return-to-ai").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notified").value(false));

        assertEquals("AI", statusOf());
        verify(sender, never()).send(anyString(), anyString());
        List<String[]> rows = audits();
        assertEquals(1, rows.size());
        assertEquals("nv-tra-ve", rows.get(0)[0]);
        assertNull(rows.get(0)[1]);
    }

    @Test
    void notifySendsTheFixedNoticeAndStoresIt() throws Exception {
        when(sender.send(eq(psid), eq(HandoffService.BACK_TO_AI_NOTICE))).thenReturn("mid.out.notice-" + id);

        mvc.perform(post("/api/handoffs/" + id + "/return-to-ai").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notifyCustomer\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notified").value(true));

        assertEquals("AI", statusOf());
        verify(sender).send(psid, HandoffService.BACK_TO_AI_NOTICE);
        assertEquals(1, outgoing(HandoffService.BACK_TO_AI_NOTICE));
        assertEquals("notice_sent", audits().get(0)[1]);
    }

    @Test
    void failedNoticeStillReturnsToAiAndIsRecorded() throws Exception {
        when(sender.send(anyString(), anyString())).thenThrow(new MessengerException("ngoài cửa sổ 24 giờ"));

        mvc.perform(post("/api/handoffs/" + id + "/return-to-ai").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notifyCustomer\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notified").value(false));

        assertEquals("AI", statusOf());
        assertEquals(0, outgoing(HandoffService.BACK_TO_AI_NOTICE));
        assertEquals("notice_failed", audits().get(0)[1]);
    }

    @Test
    void alreadyWithAiIs404WithoutAuditOrMessage() throws Exception {
        handoff.toAi(id);

        mvc.perform(post("/api/handoffs/" + id + "/return-to-ai").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notifyCustomer\":true}"))
                .andExpect(status().isNotFound());

        verify(sender, never()).send(anyString(), anyString());
        assertEquals(0, audits().size());
    }
}
