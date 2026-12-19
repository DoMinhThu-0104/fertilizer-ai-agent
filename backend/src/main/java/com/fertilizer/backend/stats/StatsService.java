package com.fertilizer.backend.stats;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** FE-07: số liệu tổng quan tính trực tiếp từ CSDL (không dữ liệu mẫu). */
@Service
public class StatsService {

    /** Ngưỡng tồn kho thấp: tồn ≤ ngưỡng này thì được liệt kê. */
    public static final int LOW_STOCK_THRESHOLD = 5;

    private static final List<String> ORDER_STATUSES = List.of("MOI", "DANG_GIAO", "DA_GIAO", "HUY");

    public record LowStock(long id, String name, int stockQty) {}

    private final JdbcClient jdbc;

    public StatsService(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    /** Luôn đủ bốn trạng thái, trạng thái chưa có đơn thì là 0. */
    public Map<String, Long> ordersByStatus() {
        Map<String, Long> result = new LinkedHashMap<>();
        ORDER_STATUSES.forEach(s -> result.put(s, 0L));
        jdbc.sql("SELECT status, count(*) AS n FROM sales_order GROUP BY status")
                .query((rs, i) -> Map.entry(rs.getString("status"), rs.getLong("n")))
                .list()
                .forEach(e -> {
                    if (result.containsKey(e.getKey())) {
                        result.put(e.getKey(), e.getValue());
                    }
                });
        return result;
    }

    public List<LowStock> lowStock() {
        return jdbc.sql("SELECT id, name, stock_qty FROM product WHERE stock_qty <= :t ORDER BY stock_qty, name, id")
                .param("t", LOW_STOCK_THRESHOLD)
                .query((rs, i) -> new LowStock(rs.getLong("id"), rs.getString("name"), rs.getInt("stock_qty")))
                .list();
    }

    public long openHandoffs() {
        return jdbc.sql("SELECT count(*) FROM conversation WHERE status = 'NGUOI'").query(Long.class).single();
    }

    public long pendingApprovals() {
        return jdbc.sql("SELECT count(*) FROM approval_request WHERE status = 'PENDING'").query(Long.class).single();
    }

    public long pendingAccounts() {
        return jdbc.sql("SELECT count(*) FROM app_user WHERE status = 'PENDING'").query(Long.class).single();
    }
}
