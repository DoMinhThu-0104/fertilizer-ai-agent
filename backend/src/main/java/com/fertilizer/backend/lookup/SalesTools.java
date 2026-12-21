package com.fertilizer.backend.lookup;

import static com.fertilizer.backend.lookup.LookupTools.vnd;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.fertilizer.backend.audit.AuditLog;
import com.fertilizer.backend.chat.ConversationContext;
import com.fertilizer.backend.llm.LlmTool;

/**
 * TV-01: công cụ tư vấn bán hàng. Mọi con số (giá tấn, phụ thu, tổng tiền, số bao) do code tính từ dữ liệu,
 * để AI không tự nhân chia hay bịa. Danh tính khách lấy từ ConversationContext, không từ tham số.
 */
public final class SalesTools {

    private SalesTools() {}

    private static final BigDecimal MAX_TON = BigDecimal.valueOf(200);

    /** Một dòng mô tả sản phẩm; liệt kê rõ thông số còn thiếu để AI không đoán. */
    static String describe(LookupService.ProductInfo p) {
        StringBuilder b = new StringBuilder(p.name()).append(": ").append(vnd(p.priceVnd())).append("/").append(p.unit());
        Long ton = p.tonPrice();
        if (ton != null) {
            b.append(" (").append(vnd(ton)).append("/tấn").append(p.pricePerTonVnd() == null ? ", quy đổi từ giá bao" : "")
                    .append(")");
        }
        b.append(", tồn ").append(p.stockQty()).append(" ").append(p.unit());
        List<String> missing = new ArrayList<>();
        part(b, missing, "dạng", p.form());
        part(b, missing, "hữu cơ", p.organicPct() == null ? null : "từ " + p.organicPct() + "%");
        part(b, missing, "độ ẩm", p.moisturePct() == null ? null : "khoảng " + p.moisturePct() + "%");
        part(b, missing, "NPK", p.npk());
        if (p.ph() != null) {
            b.append("; pH ").append(p.ph().stripTrailingZeros().toPlainString().replace('.', ','));
        }
        if (p.origin() != null) {
            b.append("; nguồn gốc ").append(p.origin());
        }
        if (p.suitableCrops() != null) {
            b.append("; hợp cây ").append(p.suitableCrops());
        }
        if (p.note() != null) {
            b.append("; ").append(p.note());
        }
        if (!missing.isEmpty()) {
            b.append("; chưa có số liệu: ").append(String.join(", ", missing));
        }
        return b.toString();
    }

    private static void part(StringBuilder b, List<String> missing, String label, String value) {
        if (value == null || value.isBlank()) {
            missing.add(label);
        } else {
            b.append("; ").append(label).append(" ").append(value);
        }
    }

    private static String actor() {
        return ConversationContext.current().map(c -> c.pageId() + ":" + c.senderId()).orElse("unknown");
    }

    static String str(Map<String, Object> args, String key, int max) {
        return args == null ? null : VnText.clip(args.get(key), max);
    }

    /** Số tấn từ tham số AI: chấp nhận số hoặc chuỗi "3", "2,5"; ngoài (0, 200] thì bỏ. */
    static BigDecimal tons(Map<String, Object> args) {
        Object v = args == null ? null : args.get("so_tan");
        if (v == null) {
            return null;
        }
        try {
            BigDecimal t = new BigDecimal(v.toString().trim().replace(',', '.'));
            return t.signum() > 0 && t.compareTo(MAX_TON) <= 0 ? t.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros() : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String days(LookupService.Zone z) {
        if (z.leadMin() == null && z.leadMax() == null) {
            return "chưa có số ngày giao cụ thể";
        }
        if (z.leadMin() == null || z.leadMax() == null || z.leadMin().equals(z.leadMax())) {
            return "giao trong khoảng " + (z.leadMax() != null ? z.leadMax() : z.leadMin()) + " ngày";
        }
        return "giao trong khoảng " + z.leadMin() + "-" + z.leadMax() + " ngày";
    }

    @Component
    public static class GoiY implements LlmTool {
        private final LookupService lookup;
        private final AuditLog audit;

        public GoiY(LookupService lookup, AuditLog audit) { this.lookup = lookup; this.audit = audit; }

        @Override public String name() { return "goi_y_san_pham"; }

        @Override public String description() {
            return "Liệt kê các loại phân đang bán kèm giá và thông số để so sánh, lọc theo cây trồng và dạng (bột, viên) "
                    + "nếu biết. Dùng khi khách hỏi chung ('có mấy loại', 'loại nào hợp cà phê', 'phân gà có loại nào') "
                    + "hoặc cần so sánh. Giới thiệu tối đa 3 loại hợp nhất và nói khác nhau ở đâu.";
        }

        @Override public Map<String, Object> parameters() {
            return Map.of("type", "object", "properties", Map.of(
                    "cay_trong", Map.of("type", "string", "description", "ví dụ: cà phê, sầu riêng, hồ tiêu"),
                    "dang", Map.of("type", "string", "description", "bột hoặc viên; bỏ trống nếu khách chưa nói")));
        }

        @Override public String execute(Map<String, Object> args) {
            String crop = str(args, "cay_trong", 40);
            String form = str(args, "dang", 20);
            List<LookupService.ProductInfo> list = lookup.suggestProducts(crop, form);
            if (list.isEmpty() && form != null) {
                list = lookup.suggestProducts(crop, null);
            }
            audit.record(actor(), "GOI_Y_SP", null, list.size() + " kết quả");
            if (list.isEmpty()) {
                return "Chưa có sản phẩm nào trong dữ liệu. Nói chưa có thông tin và mời khách gặp nhân viên.";
            }
            return list.stream().map(SalesTools::describe).collect(Collectors.joining("\n"));
        }
    }

    @Component
    public static class BaoGia implements LlmTool {
        private final LookupService lookup;
        private final AuditLog audit;

        public BaoGia(LookupService lookup, AuditLog audit) { this.lookup = lookup; this.audit = audit; }

        @Override public String name() { return "bao_gia_giao_hang"; }

        @Override public String description() {
            return "Tra phí vận chuyển, thời gian giao và đơn tối thiểu theo nơi giao (tỉnh, huyện, xã). Nếu có thêm "
                    + "tên sản phẩm và số tấn thì tính luôn tổng tiền tạm tính. Dùng khi khách hỏi phí xe, ship về đâu, "
                    + "bao lâu tới, hoặc tổng bao nhiêu tiền. Chỉ đọc đúng số trong kết quả, không tự cộng nhân.";
        }

        @Override public Map<String, Object> parameters() {
            return Map.of("type", "object", "properties", Map.of(
                    "dia_diem", Map.of("type", "string", "description", "nơi giao khách nói, ví dụ: Long Giao, Cẩm Mỹ"),
                    "ten_san_pham", Map.of("type", "string"),
                    "so_tan", Map.of("type", "number", "description", "số tấn khách muốn lấy")),
                    "required", List.of("dia_diem"));
        }

        @Override public String execute(Map<String, Object> args) {
            String place = str(args, "dia_diem", 80);
            var zone = place == null ? java.util.Optional.<LookupService.Zone>empty() : lookup.zoneFor(place);
            audit.record(actor(), "BAO_GIA", null, zone.map(LookupService.Zone::name).orElse("không rõ vùng"));
            if (zone.isEmpty()) {
                return "Chưa có bảng giao hàng cho nơi này. Hỏi khách tỉnh/huyện cụ thể; nếu vẫn không có thì nói "
                        + "nhân viên sẽ báo phí xe và mời khách nhắn 'gặp nhân viên'.";
            }
            LookupService.Zone z = zone.get();
            StringBuilder b = new StringBuilder("Vùng ").append(z.name()).append(": ");
            if (z.surchargePerTon() == null) {
                b.append("chưa có phụ thu vận chuyển chính thức, nhân viên sẽ báo");
            } else if (z.surchargePerTon() == 0) {
                b.append("không phụ thu vận chuyển (giá đã gồm giao tận vườn)");
            } else {
                b.append("phụ thu vận chuyển ").append(vnd(z.surchargePerTon())).append("/tấn");
            }
            b.append("; ").append(days(z)).append("; nhận đơn từ ")
                    .append(z.minOrderTon().stripTrailingZeros().toPlainString().replace('.', ',')).append(" tấn");
            if (z.note() != null) {
                b.append("; ").append(z.note());
            }
            BigDecimal t = tons(args);
            String name = str(args, "ten_san_pham", 60);
            if (t == null || name == null) {
                return b.append(".").toString();
            }
            List<LookupService.ProductInfo> found = lookup.findProducts(name);
            if (found.size() != 1) {
                return b.append(". Chưa tính được tổng: ")
                        .append(found.isEmpty() ? "không tìm thấy sản phẩm" : "có nhiều sản phẩm khớp tên, hỏi khách chọn loại nào")
                        .append(".").toString();
            }
            LookupService.ProductInfo p = found.get(0);
            String tStr = t.toPlainString().replace('.', ',');
            if (t.compareTo(z.minOrderTon()) < 0) {
                b.append(". ").append(tStr).append(" tấn dưới mức đơn tối thiểu của vùng này");
            }
            Long ton = p.tonPrice();
            if (ton == null) {
                return b.append(". Chưa tính được tổng vì ").append(p.name()).append(" chưa có giá theo tấn.").toString();
            }
            long goods = BigDecimal.valueOf(ton).multiply(t).setScale(0, RoundingMode.HALF_UP).longValue();
            b.append(". Tạm tính ").append(tStr).append(" tấn ").append(p.name()).append(": tiền hàng ").append(vnd(goods));
            if (z.surchargePerTon() != null) {
                long ship = BigDecimal.valueOf(z.surchargePerTon()).multiply(t).setScale(0, RoundingMode.HALF_UP).longValue();
                b.append(" + vận chuyển ").append(vnd(ship)).append(" = tổng ").append(vnd(goods + ship));
            } else {
                b.append(", chưa gồm phí xe");
            }
            if (p.kgPerUnit() != null) {
                long bags = t.multiply(BigDecimal.valueOf(1000)).divide(p.kgPerUnit(), 0, RoundingMode.CEILING).longValue();
                b.append("; khoảng ").append(bags).append(" ").append(p.unit());
            }
            return b.append(". Đây là giá tạm tính, nhân viên xác nhận khi chốt đơn.").toString();
        }
    }

    @Component
    public static class GhiNhuCau implements LlmTool {
        private final LookupService lookup;
        private final AuditLog audit;

        public GhiNhuCau(LookupService lookup, AuditLog audit) { this.lookup = lookup; this.audit = audit; }

        @Override public String name() { return "ghi_nhu_cau"; }

        @Override public String description() {
            return "Ghi lại nhu cầu của khách đang chat (cây trồng, nơi giao, số lượng, loại quan tâm) để nhân viên "
                    + "theo dõi. Gọi mỗi khi khách nói thêm một trong các thông tin đó; chỉ gửi trường mới biết. "
                    + "Kết quả trả về toàn bộ nhu cầu đã ghi: dựa vào đó để không hỏi lại điều khách đã nói. "
                    + "Không ghi số điện thoại hay thông tin của người khác.";
        }

        @Override public Map<String, Object> parameters() {
            return Map.of("type", "object", "properties", Map.of(
                    "cay_trong", Map.of("type", "string"),
                    "dia_diem", Map.of("type", "string"),
                    "so_luong", Map.of("type", "string", "description", "ví dụ: 3 tấn, 2-5 tấn, 20 bao"),
                    "san_pham", Map.of("type", "string"),
                    "ghi_chu", Map.of("type", "string", "description", "mối lo của khách, ví dụ: sợ nóng rễ, đất dốc")));
        }

        @Override public String execute(Map<String, Object> args) {
            var ctx = ConversationContext.current();
            var n = new LookupService.Need(str(args, "cay_trong", 120), noPhone(str(args, "dia_diem", 120)),
                    str(args, "so_luong", 120), str(args, "san_pham", 120), noPhone(str(args, "ghi_chu", 300)));
            if (ctx.isEmpty()) {
                return "Đã ghi nhận trong cuộc trò chuyện này (chưa lưu vì không phải hội thoại Messenger).";
            }
            var saved = lookup.saveNeed(ctx.get().pageId(), ctx.get().senderId(), n);
            audit.record(actor(), "GHI_NHU_CAU", null, null);
            return "Đã ghi nhu cầu: cây " + orDash(saved.crop()) + "; nơi giao " + orDash(saved.location())
                    + "; số lượng " + orDash(saved.quantity()) + "; sản phẩm " + orDash(saved.product())
                    + "; ghi chú " + orDash(saved.note()) + ".";
        }

        private static String orDash(String s) { return s == null ? "chưa rõ" : s; }

        /** Không lưu số điện thoại vào bảng nhu cầu (ngoài phạm vi, dễ lộ dữ liệu cá nhân). */
        static String noPhone(String s) {
            return s == null ? null : VnText.clip(s.replaceAll("(?<!\\d)(\\+?84|0)[\\d .-]{8,12}\\d", "[đã bỏ số]"), 300);
        }
    }
}
