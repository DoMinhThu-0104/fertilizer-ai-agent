package com.fertilizer.backend.portal;

import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Dữ liệu "cổng khách" để nhân viên xem thử với tư cách một khách. Chỉ đọc.
 * Chỉ trả các trường cổng khách hiển thị: tên, công nợ, đơn gần đây, giá và tồn.
 * Không trả số điện thoại, địa chỉ hay PSID.
 */
@Service
public class StaffPortalService {

    public record CustomerRef(long id, String name) {}
    public record RecentOrder(long id, OffsetDateTime createdAt, String items, long totalVnd, String status) {}
    public record PriceRow(String name, String unit, long priceVnd, int stockQty) {}
    public record PortalView(CustomerRef customer, long debtVnd, Long creditLimitVnd,
                             List<RecentOrder> orders, List<PriceRow> prices, Long conversationId) {}

    private final JdbcClient jdbc;

    public StaffPortalService(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    /** Danh sách khách rút gọn (id, tên); tìm theo tên, không phân biệt dấu. */
    public List<CustomerRef> customers(String q) {
        String needle = fold(q == null ? "" : q.trim());
        return jdbc.sql("SELECT id, display_name FROM customer ORDER BY display_name, id LIMIT 500")
                .query((rs, i) -> new CustomerRef(rs.getLong("id"), rs.getString("display_name")))
                .list().stream()
                .filter(c -> needle.isEmpty() || fold(c.name()).contains(needle))
                .limit(50)
                .toList();
    }

    public Optional<PortalView> view(long customerId) {
        Optional<Object[]> head = jdbc.sql("SELECT id, display_name, debt_vnd FROM customer WHERE id = :id")
                .param("id", customerId)
                .query((rs, i) -> new Object[] {rs.getLong("id"), rs.getString("display_name"), rs.getLong("debt_vnd")})
                .optional();
        if (head.isEmpty()) return Optional.empty();
        Object[] h = head.get();

        List<RecentOrder> orders = jdbc.sql("""
                SELECT o.id, o.created_at, o.total_vnd, o.status,
                       (SELECT string_agg(p.name || ' x' || i.qty, ', ' ORDER BY i.id)
                          FROM order_item i JOIN product p ON p.id = i.product_id WHERE i.order_id = o.id) AS items
                FROM sales_order o WHERE o.customer_id = :id
                ORDER BY o.created_at DESC, o.id DESC LIMIT 5
                """)
                .param("id", customerId)
                .query((rs, i) -> new RecentOrder(rs.getLong("id"), rs.getObject("created_at", OffsetDateTime.class),
                        rs.getString("items"), rs.getLong("total_vnd"), rs.getString("status")))
                .list();

        List<PriceRow> prices = jdbc.sql("SELECT name, unit, price_vnd, stock_qty FROM product ORDER BY name LIMIT 20")
                .query((rs, i) -> new PriceRow(rs.getString("name"), rs.getString("unit"),
                        rs.getLong("price_vnd"), rs.getInt("stock_qty")))
                .list();

        Long conversationId = jdbc.sql("""
                SELECT c.id FROM conversation c
                JOIN customer_link l ON l.page_id = c.page_id AND l.sender_id = c.sender_id
                WHERE l.customer_id = :id ORDER BY c.last_message_at DESC LIMIT 1
                """)
                .param("id", customerId).query(Long.class).optional().orElse(null);

        // Chưa có cột hạn mức trong CSDL: trả null để giao diện ghi "chưa có", không tự đặt số.
        return Optional.of(new PortalView(new CustomerRef((long) h[0], (String) h[1]), (long) h[2], null,
                orders, prices, conversationId));
    }

    static String fold(String s) {
        String n = Normalizer.normalize(s.toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('đ', 'd');
    }
}
