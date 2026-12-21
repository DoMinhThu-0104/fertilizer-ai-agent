package com.fertilizer.backend.lookup;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Tra cứu dữ liệu nghiệp vụ. Dữ liệu theo khách luôn lọc theo customerId do hệ thống xác định. */
@Service
public class LookupService {

    public record ProductInfo(String name, String unit, long priceVnd, int stockQty,
                              String form, Integer organicPct, Integer moisturePct, String npk, BigDecimal ph,
                              String origin, BigDecimal kgPerUnit, Long pricePerTonVnd, String suitableCrops,
                              String note) {
        public ProductInfo(String name, String unit, long priceVnd, int stockQty) {
            this(name, unit, priceVnd, stockQty, null, null, null, null, null, null, null, null, null, null);
        }

        /** Giá mỗi tấn: số nhập sẵn, nếu không có thì quy đổi từ giá bao khi biết khối lượng bao. */
        public Long tonPrice() {
            if (pricePerTonVnd != null) {
                return pricePerTonVnd;
            }
            if (kgPerUnit == null || kgPerUnit.signum() <= 0) {
                return null;
            }
            return BigDecimal.valueOf(priceVnd).multiply(BigDecimal.valueOf(1000))
                    .divide(kgPerUnit, 0, RoundingMode.HALF_UP).longValue();
        }
    }

    public record Zone(String name, String keywords, Long surchargePerTon, Integer leadMin, Integer leadMax,
                       BigDecimal minOrderTon, String note) {}

    public record Need(String crop, String location, String quantity, String product, String note) {}

    public record OrderInfo(long id, String status, long totalVnd) {}

    private final JdbcClient jdbc;

    public LookupService(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    private static final String PRODUCT_COLS = """
            name, unit, price_vnd, stock_qty, form, organic_pct, moisture_pct, npk, ph, origin,
            kg_per_unit, price_per_ton_vnd, suitable_crops, note""";

    private static ProductInfo product(ResultSet rs) throws SQLException {
        return new ProductInfo(rs.getString("name"), rs.getString("unit"), rs.getLong("price_vnd"),
                rs.getInt("stock_qty"), rs.getString("form"), rs.getObject("organic_pct", Integer.class),
                rs.getObject("moisture_pct", Integer.class), rs.getString("npk"), rs.getBigDecimal("ph"),
                rs.getString("origin"), rs.getBigDecimal("kg_per_unit"), rs.getObject("price_per_ton_vnd", Long.class),
                rs.getString("suitable_crops"), rs.getString("note"));
    }

    private List<ProductInfo> allProducts() {
        return jdbc.sql("SELECT " + PRODUCT_COLS + " FROM product ORDER BY name LIMIT 500")
                .query((rs, i) -> product(rs)).list();
    }

    /**
     * Tìm theo từ khóa, không phân biệt hoa thường và dấu; tối đa 5 kết quả. Ưu tiên sản phẩm chứa đủ mọi từ,
     * nếu không có thì lấy sản phẩm chứa nhiều từ nhất. Không dùng ký tự đại diện từ người dùng.
     */
    public List<ProductInfo> findProducts(String query) {
        String q = query == null ? "" : query.trim();
        if (q.length() < 2 || q.length() > 60) {
            return List.of();
        }
        List<String> words = VnText.tokens(q);
        if (words.isEmpty()) {
            words = List.of(VnText.fold(q));
        }
        final List<String> w = words;
        List<Map.Entry<ProductInfo, Integer>> scored = new ArrayList<>();
        for (ProductInfo p : allProducts()) {
            String hay = VnText.fold(p.name() + " " + (p.form() == null ? "" : p.form()));
            int score = (int) w.stream().filter(hay::contains).count();
            if (score > 0) {
                scored.add(Map.entry(p, score));
            }
        }
        int best = scored.stream().mapToInt(Map.Entry::getValue).max().orElse(0);
        return scored.stream().filter(e -> e.getValue() == best)
                .map(Map.Entry::getKey).limit(5).toList();
    }

    /** Gợi ý để so sánh: lọc theo cây trồng và dạng nếu có; còn hàng trước, hữu cơ cao trước; tối đa 6. */
    public List<ProductInfo> suggestProducts(String crop, String form) {
        String c = VnText.fold(crop);
        String f = VnText.fold(form);
        return allProducts().stream()
                .filter(p -> c.isEmpty() || p.suitableCrops() == null || VnText.fold(p.suitableCrops()).contains(c))
                .filter(p -> f.isEmpty() || VnText.fold(p.form()).contains(f))
                .sorted(Comparator.comparing((ProductInfo p) -> p.stockQty() > 0 ? 0 : 1)
                        .thenComparing(p -> p.organicPct() == null ? -1 : p.organicPct(), Comparator.reverseOrder()))
                .limit(6).toList();
    }

    /** Vùng có từ khóa dài nhất nằm trong địa điểm khách gõ (xã/huyện cụ thể thắng tỉnh). */
    public Optional<Zone> zoneFor(String location) {
        String loc = " " + VnText.words(location) + " ";
        if (loc.isBlank()) {
            return Optional.empty();
        }
        Zone best = null;
        int bestLen = 0;
        for (Zone z : jdbc.sql("""
                SELECT name, keywords, surcharge_vnd_per_ton, lead_days_min, lead_days_max, min_order_ton, note
                FROM delivery_zone ORDER BY id LIMIT 200
                """).query((rs, i) -> new Zone(rs.getString("name"), rs.getString("keywords"),
                        rs.getObject("surcharge_vnd_per_ton", Long.class), rs.getObject("lead_days_min", Integer.class),
                        rs.getObject("lead_days_max", Integer.class), rs.getBigDecimal("min_order_ton"),
                        rs.getString("note"))).list()) {
            for (String k : (z.name() + "," + z.keywords()).split(",")) {
                String kk = VnText.words(k);
                if (kk.length() >= 2 && loc.contains(" " + kk + " ") && kk.length() > bestLen) {
                    best = z;
                    bestLen = kk.length();
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Ghi hoặc bổ sung nhu cầu của hội thoại; trường không gửi thì giữ giá trị cũ. */
    public Need saveNeed(String pageId, String senderId, Need n) {
        return jdbc.sql("""
                INSERT INTO customer_need (page_id, sender_id, crop, location, quantity, product, note)
                VALUES (:p, :s, :c, :l, :q, :pr, :n)
                ON CONFLICT (page_id, sender_id) DO UPDATE SET
                    crop = COALESCE(EXCLUDED.crop, customer_need.crop),
                    location = COALESCE(EXCLUDED.location, customer_need.location),
                    quantity = COALESCE(EXCLUDED.quantity, customer_need.quantity),
                    product = COALESCE(EXCLUDED.product, customer_need.product),
                    note = COALESCE(EXCLUDED.note, customer_need.note),
                    updated_at = now()
                RETURNING crop, location, quantity, product, note
                """)
                .param("p", pageId).param("s", senderId).param("c", n.crop()).param("l", n.location())
                .param("q", n.quantity()).param("pr", n.product()).param("n", n.note())
                .query((rs, i) -> new Need(rs.getString("crop"), rs.getString("location"), rs.getString("quantity"),
                        rs.getString("product"), rs.getString("note")))
                .single();
    }

    /** Nhu cầu của một hội thoại theo id hội thoại (cho trang Hội thoại của nhân viên). */
    public Optional<Need> needForConversation(long conversationId) {
        return jdbc.sql("""
                SELECT n.crop, n.location, n.quantity, n.product, n.note FROM customer_need n
                JOIN conversation c ON c.page_id = n.page_id AND c.sender_id = n.sender_id
                WHERE c.id = :id
                """)
                .param("id", conversationId)
                .query((rs, i) -> new Need(rs.getString("crop"), rs.getString("location"), rs.getString("quantity"),
                        rs.getString("product"), rs.getString("note")))
                .optional();
    }

    public Optional<Need> needFor(String pageId, String senderId) {
        return jdbc.sql("SELECT crop, location, quantity, product, note FROM customer_need WHERE page_id = :p AND sender_id = :s")
                .param("p", pageId).param("s", senderId)
                .query((rs, i) -> new Need(rs.getString("crop"), rs.getString("location"), rs.getString("quantity"),
                        rs.getString("product"), rs.getString("note")))
                .optional();
    }

    public Optional<Long> customerFor(String pageId, String senderId) {
        return jdbc.sql("SELECT customer_id FROM customer_link WHERE page_id = :p AND sender_id = :s")
                .param("p", pageId).param("s", senderId)
                .query(Long.class).optional();
    }

    public List<OrderInfo> recentOrders(long customerId) {
        return jdbc.sql("""
                SELECT id, status, total_vnd FROM sales_order
                WHERE customer_id = :c ORDER BY created_at DESC LIMIT 3
                """)
                .param("c", customerId)
                .query((rs, i) -> new OrderInfo(rs.getLong("id"), rs.getString("status"), rs.getLong("total_vnd")))
                .list();
    }

    public long debt(long customerId) {
        return jdbc.sql("SELECT debt_vnd FROM customer WHERE id = :c")
                .param("c", customerId).query(Long.class).optional().orElse(0L);
    }
}
