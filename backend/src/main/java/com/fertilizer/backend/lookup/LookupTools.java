package com.fertilizer.backend.lookup;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.fertilizer.backend.audit.AuditLog;
import com.fertilizer.backend.chat.ConversationContext;
import com.fertilizer.backend.llm.LlmTool;

/** Bốn công cụ nghiệp vụ. Danh tính khách luôn lấy từ ConversationContext, không từ tham số do AI sinh. */
public final class LookupTools {

    private LookupTools() {}

    static String vnd(long v) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi")).format(v) + " đồng";
    }

    private static String actor() {
        return ConversationContext.current().map(c -> c.pageId() + ":" + c.senderId()).orElse("unknown");
    }

    private static final String NOT_LINKED =
            "Khách chưa được liên kết hồ sơ nên không được xem dữ liệu cá nhân. Hãy bảo khách liên hệ nhân viên "
                    + "để nhận mã liên kết, rồi nhắn mã đó vào đây.";

    @Component
    public static class TraGia implements LlmTool {
        private final LookupService lookup;
        private final AuditLog audit;

        public TraGia(LookupService lookup, AuditLog audit) { this.lookup = lookup; this.audit = audit; }

        @Override public String name() { return "tra_gia_ton_kho"; }

        @Override public String description() {
            return "Tra giá (theo bao và theo tấn), tồn kho và thông số (dạng, % hữu cơ, độ ẩm, NPK, pH, cây hợp) "
                    + "của sản phẩm theo tên hoặc từ khóa, gõ không dấu cũng được. Dùng cho mọi khách. "
                    + "Chỉ nêu đúng số trong kết quả; mục ghi 'chưa có số liệu' thì nói thẳng là chưa có, không đoán.";
        }

        @Override public Map<String, Object> parameters() {
            return Map.of("type", "object",
                    "properties", Map.of("ten_san_pham", Map.of("type", "string")),
                    "required", List.of("ten_san_pham"));
        }

        @Override public String execute(Map<String, Object> args) {
            Object q = args == null ? null : args.get("ten_san_pham");
            List<LookupService.ProductInfo> found = lookup.findProducts(q == null ? null : q.toString());
            audit.record(actor(), "TRA_GIA", null, found.size() + " kết quả");
            if (found.isEmpty()) {
                return "Không tìm thấy sản phẩm trong dữ liệu. Nói chưa có thông tin và mời khách gặp nhân viên.";
            }
            return found.stream().map(SalesTools::describe).collect(Collectors.joining("\n"));
        }
    }

    @Component
    public static class TraDonHang implements LlmTool {
        private final LookupService lookup;
        private final AuditLog audit;

        public TraDonHang(LookupService lookup, AuditLog audit) { this.lookup = lookup; this.audit = audit; }

        @Override public String name() { return "tra_don_hang"; }

        @Override public String description() {
            return "Xem các đơn gần nhất của CHÍNH khách đang chat (đã liên kết hồ sơ). Không nhận mã khách.";
        }

        @Override public Map<String, Object> parameters() { return Map.of("type", "object", "properties", Map.of()); }

        @Override public String execute(Map<String, Object> args) {
            var ctx = ConversationContext.current();
            if (ctx.isEmpty()) { return NOT_LINKED; }
            var customer = lookup.customerFor(ctx.get().pageId(), ctx.get().senderId());
            if (customer.isEmpty()) {
                audit.record(actor(), "TRA_DON_TU_CHOI", null, "chưa liên kết");
                return NOT_LINKED;
            }
            var orders = lookup.recentOrders(customer.get());
            audit.record(actor(), "TRA_DON", "customer:" + customer.get(), orders.size() + " đơn");
            if (orders.isEmpty()) { return "Khách chưa có đơn hàng."; }
            return orders.stream().map(o -> "Đơn #" + o.id() + ": " + o.status() + ", " + vnd(o.totalVnd()))
                    .collect(Collectors.joining("\n"));
        }
    }

    @Component
    public static class TraCongNo implements LlmTool {
        private final LookupService lookup;
        private final AuditLog audit;

        public TraCongNo(LookupService lookup, AuditLog audit) { this.lookup = lookup; this.audit = audit; }

        @Override public String name() { return "tra_cong_no"; }

        @Override public String description() {
            return "Xem công nợ của CHÍNH khách đang chat (đã liên kết hồ sơ). Không nhận mã khách.";
        }

        @Override public Map<String, Object> parameters() { return Map.of("type", "object", "properties", Map.of()); }

        @Override public String execute(Map<String, Object> args) {
            var ctx = ConversationContext.current();
            if (ctx.isEmpty()) { return NOT_LINKED; }
            var customer = lookup.customerFor(ctx.get().pageId(), ctx.get().senderId());
            if (customer.isEmpty()) {
                audit.record(actor(), "TRA_NO_TU_CHOI", null, "chưa liên kết");
                return NOT_LINKED;
            }
            audit.record(actor(), "TRA_NO", "customer:" + customer.get(), null);
            return "Công nợ hiện tại: " + vnd(lookup.debt(customer.get()));
        }
    }
}
