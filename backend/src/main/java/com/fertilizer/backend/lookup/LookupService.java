package com.fertilizer.backend.lookup;

import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Tra cứu dữ liệu nghiệp vụ. Dữ liệu theo khách luôn lọc theo customerId do hệ thống xác định. */
@Service
public class LookupService {

    public record ProductInfo(String name, String unit, long priceVnd, int stockQty) {}
    public record OrderInfo(long id, String status, long totalVnd) {}

    private final JdbcClient jdbc;

    public LookupService(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    /** Khớp tên không phân biệt hoa thường; tối đa 3 kết quả. Không dùng ký tự đại diện từ người dùng. */
    public List<ProductInfo> findProducts(String query) {
        String q = query == null ? "" : query.trim();
        if (q.length() < 2 || q.length() > 60) {
            return List.of();
        }
        String escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return jdbc.sql("""
                SELECT name, unit, price_vnd, stock_qty FROM product
                WHERE lower(name) LIKE lower(:p) ESCAPE '\\' ORDER BY name LIMIT 3
                """)
                .param("p", "%" + escaped + "%")
                .query((rs, i) -> new ProductInfo(rs.getString("name"), rs.getString("unit"),
                        rs.getLong("price_vnd"), rs.getInt("stock_qty")))
                .list();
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
