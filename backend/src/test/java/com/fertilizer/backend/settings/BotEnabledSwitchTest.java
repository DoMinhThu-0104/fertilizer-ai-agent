package com.fertilizer.backend.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import javax.sql.DataSource;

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

import com.fertilizer.backend.chat.MessageStore;
import com.fertilizer.backend.chat.MessengerEvent;
import com.fertilizer.backend.chat.MessengerSender;
import com.fertilizer.backend.chat.ReplyService;
import com.fertilizer.backend.llm.AgentService;
import com.fertilizer.backend.llm.LlmClient;

/** FE-08: công tắc bot_enabled. AgentService và MessengerSender là đối tượng giả: không gọi mô hình hay mạng. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "MANAGER")
class BotEnabledSwitchTest {

    @Autowired MockMvc mvc;
    @Autowired DataSource dataSource;
    @Autowired ReplyService replyService;
    @Autowired MessageStore store;
    @MockitoBean AgentService agent;
    @MockitoBean MessengerSender sender;

    private void setBot(boolean enabled) throws Exception {
        mvc.perform(post("/api/bot-settings").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"botEnabled\":" + enabled + ",\"maxDiscountPercent\":0}")).andExpect(status().isOk());
    }

    private MessengerEvent incoming(String text) {
        String id = String.valueOf(System.nanoTime());
        MessengerEvent e = new MessengerEvent("page-" + id, "user-" + id, "mid.in." + id, text, Instant.now());
        store.saveIncoming(e);
        return e;
    }

    private String[] conversation(MessengerEvent e) {
        return JdbcClient.create(dataSource).sql("SELECT status, handoff_reason FROM conversation WHERE page_id = :p AND sender_id = :s")
                .param("p", e.pageId()).param("s", e.senderId())
                .query((rs, i) -> new String[] {rs.getString("status"), rs.getString("handoff_reason")}).single();
    }

    @Test
    void disabledBotKeepsTheMessageButDoesNotCallTheModelAndHandsOverToHumans() throws Exception {
        setBot(false);
        MessengerEvent e = incoming("Giá phân DAP bao nhiêu?");

        replyService.reply(e);

        verify(agent, never()).reply(anyList(), anyString());
        verify(sender, never()).send(anyString(), anyString());
        String[] c = conversation(e);
        assertEquals("NGUOI", c[0]);
        assertEquals("BOT_TAT", c[1]);
        assertEquals(1, JdbcClient.create(dataSource).sql("SELECT count(*) FROM message m JOIN conversation c ON c.id = m.conversation_id WHERE c.page_id = :p AND m.direction = 'IN'")
                .param("p", e.pageId()).query(Integer.class).single());
        assertEquals(1, JdbcClient.create(dataSource).sql("SELECT count(*) FROM conversation WHERE status = 'NGUOI' AND handoff_reason = 'BOT_TAT' AND page_id = :p")
                .param("p", e.pageId()).query(Integer.class).single());
    }

    @Test
    void enabledBotStillRepliesAsBefore() throws Exception {
        setBot(true);
        MessengerEvent e = incoming("Giá phân DAP bao nhiêu?");
        when(agent.reply(anyList(), eq("Giá phân DAP bao nhiêu?"))).thenReturn(new LlmClient.Reply("Bạn cho mình xin số lượng nhé.", "test"));
        when(sender.send(e.senderId(), "Bạn cho mình xin số lượng nhé.")).thenReturn("mid.out.1");

        replyService.reply(e);

        verify(agent).reply(anyList(), eq("Giá phân DAP bao nhiêu?"));
        verify(sender).send(e.senderId(), "Bạn cho mình xin số lượng nhé.");
        assertEquals("AI", conversation(e)[0]);
    }
}
