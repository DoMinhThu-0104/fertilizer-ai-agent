package com.fertilizer.backend.lookup;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fertilizer.backend.audit.AuditLog;
import com.fertilizer.backend.chat.ConversationContext;

class LookupToolsTest {

    private final LookupService lookup = mock(LookupService.class);
    private final AuditLog audit = mock(AuditLog.class);

    @AfterEach
    void cleanUp() {
        ConversationContext.close();
    }

    @Test
    void priceListsOnlyDatabaseFigures() {
        when(lookup.findProducts("NPK")).thenReturn(List.of(new LookupService.ProductInfo("NPK 16-16-8", "bao", 420000, 35)));
        String out = new LookupTools.TraGia(lookup, audit).execute(Map.of("ten_san_pham", "NPK"));
        assertTrue(out.contains("NPK 16-16-8"));
        assertTrue(out.contains("35"));
    }

    @Test
    void priceNotFoundDoesNotInventNumbers() {
        when(lookup.findProducts("xyz")).thenReturn(List.of());
        String out = new LookupTools.TraGia(lookup, audit).execute(Map.of("ten_san_pham", "xyz"));
        assertTrue(out.contains("Không tìm thấy"));
        assertFalse(out.matches(".*\\d{4,}.*"));
    }

    @Test
    void ordersRefusedWhenNotLinked() {
        ConversationContext.open("P1", "U1");
        when(lookup.customerFor("P1", "U1")).thenReturn(Optional.empty());
        String out = new LookupTools.TraDonHang(lookup, audit).execute(Map.of());
        assertTrue(out.contains("chưa được liên kết"));
        verify(lookup, never()).recentOrders(anyLong());
    }

    @Test
    void ordersUseCustomerOfCurrentConversationNotArguments() {
        ConversationContext.open("P1", "U1");
        when(lookup.customerFor("P1", "U1")).thenReturn(Optional.of(7L));
        when(lookup.recentOrders(7L)).thenReturn(List.of(new LookupService.OrderInfo(11, "DANG_GIAO", 1000000)));
        String out = new LookupTools.TraDonHang(lookup, audit).execute(Map.of("customer_id", 99));
        assertTrue(out.contains("#11"));
        verify(lookup, never()).recentOrders(99L);
    }

    @Test
    void debtRefusedWhenNoContext() {
        String out = new LookupTools.TraCongNo(lookup, audit).execute(Map.of());
        assertTrue(out.contains("chưa được liên kết"));
        verify(lookup, never()).debt(anyLong());
    }

    @Test
    void debtForLinkedCustomerIsAudited() {
        ConversationContext.open("P1", "U1");
        when(lookup.customerFor("P1", "U1")).thenReturn(Optional.of(7L));
        when(lookup.debt(7L)).thenReturn(2500000L);
        String out = new LookupTools.TraCongNo(lookup, audit).execute(Map.of());
        assertTrue(out.contains("Công nợ"));
        verify(audit).record("P1:U1", "TRA_NO", "customer:7", null);
    }
}
