package com.fertilizer.backend.lookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fertilizer.backend.chat.ConversationContext;

class LienKetKhachTest {

    private final CustomerLinkService links = mock(CustomerLinkService.class);

    @AfterEach
    void cleanUp() {
        ConversationContext.close();
    }

    @Test
    void linkToolUsesConversationIdentity() {
        ConversationContext.open("P1", "U1");
        when(links.redeem("P1", "U1", "ABCD2345")).thenReturn(CustomerLinkService.Result.LINKED);
        String out = new LienKetKhachTool(links).execute(Map.of("ma", "ABCD2345", "sender_id", "KHAC"));
        assertTrue(out.contains("thành công"));
    }

    @Test
    void codeNormalizationAcceptsOnlyValidCodes() {
        assertEquals("ABCD2345", CustomerLinkService.normalize(" abcd-2345 "));
        assertNull(CustomerLinkService.normalize("ABC"));
        assertNull(CustomerLinkService.normalize("ABCD0OIL")); // ký tự dễ nhầm không nằm trong bảng chữ
        assertNull(CustomerLinkService.normalize(null));
    }

    @Test
    void hashIsStableAndNotThePlainCode() {
        assertEquals(CustomerLinkService.hash("ABCD2345"), CustomerLinkService.hash("ABCD2345"));
        assertFalse(CustomerLinkService.hash("ABCD2345").contains("ABCD2345"));
    }
}
