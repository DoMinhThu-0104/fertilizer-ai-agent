package com.fertilizer.backend.lookup;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fertilizer.backend.audit.AuditLog;
import com.fertilizer.backend.chat.ConversationContext;

class SalesToolsTest {

    private final LookupService lookup = mock(LookupService.class);
    private final AuditLog audit = mock(AuditLog.class);

    private static final LookupService.ProductInfo VIEN = new LookupService.ProductInfo(
            "Phân gà nguyên chất viên", "bao 25kg", 165000, 400, "viên", 60, 20, null, null, null,
            BigDecimal.valueOf(25), 6600000L, "cà phê", "không vón cục");

    private static LookupService.Zone zone(Long surcharge) {
        return new LookupService.Zone("Đắk Lắk", "đắk lắk", surcharge, null, null, BigDecimal.ONE, "cần ghép xe");
    }

    @AfterEach
    void cleanUp() {
        ConversationContext.close();
    }

    @Test
    void describeListsSpecsAndMissingFields() {
        String s = SalesTools.describe(VIEN);
        assertTrue(s.contains("6.600.000 đồng/tấn"));
        assertTrue(s.contains("hữu cơ từ 60%"));
        assertTrue(s.contains("độ ẩm khoảng 20%"));
        assertTrue(s.contains("chưa có số liệu: NPK"));
    }

    @Test
    void quoteComputesTotalWithSurchargeAndBags() {
        when(lookup.zoneFor("Buôn Ma Thuột")).thenReturn(Optional.of(zone(100000L)));
        when(lookup.findProducts("phân gà viên")).thenReturn(List.of(VIEN));
        String out = new SalesTools.BaoGia(lookup, audit)
                .execute(Map.of("dia_diem", "Buôn Ma Thuột", "ten_san_pham", "phân gà viên", "so_tan", 3));
        assertTrue(out.contains("tiền hàng 19.800.000 đồng"), out);
        assertTrue(out.contains("vận chuyển 300.000 đồng"), out);
        assertTrue(out.contains("tổng 20.100.000 đồng"), out);
        assertTrue(out.contains("120 bao 25kg"), out);
        assertTrue(out.contains("ghép xe"), out);
    }

    @Test
    void quoteWithUnknownSurchargeDoesNotInventShipping() {
        when(lookup.zoneFor("Gia Lai")).thenReturn(Optional.of(zone(null)));
        when(lookup.findProducts("viên")).thenReturn(List.of(VIEN));
        String out = new SalesTools.BaoGia(lookup, audit)
                .execute(Map.of("dia_diem", "Gia Lai", "ten_san_pham", "viên", "so_tan", "2,5"));
        assertTrue(out.contains("nhân viên sẽ báo"), out);
        assertTrue(out.contains("tiền hàng 16.500.000 đồng, chưa gồm phí xe"), out);
        assertFalse(out.contains("tổng"), out);
    }

    @Test
    void quoteUnknownPlaceAsksForProvince() {
        when(lookup.zoneFor(anyString())).thenReturn(Optional.empty());
        String out = new SalesTools.BaoGia(lookup, audit).execute(Map.of("dia_diem", "Hà Giang"));
        assertTrue(out.contains("Chưa có bảng giao hàng"));
    }

    @Test
    void quoteRejectsAbsurdTonnage() {
        when(lookup.zoneFor("Cẩm Mỹ")).thenReturn(Optional.of(zone(0L)));
        String out = new SalesTools.BaoGia(lookup, audit)
                .execute(Map.of("dia_diem", "Cẩm Mỹ", "ten_san_pham", "viên", "so_tan", 99999));
        assertFalse(out.contains("Tạm tính"));
        verify(lookup, never()).findProducts(anyString());
    }

    @Test
    void needUsesConversationIdentityAndDropsPhoneNumbers() {
        ConversationContext.open("P1", "U1");
        when(lookup.saveNeed(any(), any(), any())).thenAnswer(i -> i.getArgument(2));
        String out = new SalesTools.GhiNhuCau(lookup, audit)
                .execute(Map.of("cay_trong", "sầu riêng", "ghi_chu", "gọi em 0912 345 678 nha", "sender_id", "U999"));
        verify(lookup).saveNeed(org.mockito.ArgumentMatchers.eq("P1"), org.mockito.ArgumentMatchers.eq("U1"), any());
        assertTrue(out.contains("sầu riêng"));
        assertFalse(out.contains("345"), out);
    }

    @Test
    void needWithoutConversationIsNotSaved() {
        String out = new SalesTools.GhiNhuCau(lookup, audit).execute(Map.of("cay_trong", "cà phê"));
        assertTrue(out.contains("chưa lưu"));
        verify(lookup, never()).saveNeed(any(), any(), any());
    }
}
