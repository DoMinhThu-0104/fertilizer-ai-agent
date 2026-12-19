package com.fertilizer.backend.catalog;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Quản lý sản phẩm, khách hàng và đơn hàng. Đặt đơn trừ tồn kho trong một giao dịch; hủy đơn hoàn lại tồn kho. */
@Service
public class CatalogService {

    public record Product(long id, String name, String unit, long priceVnd, int stockQty) {}
    public record Customer(long id, String displayName, long debtVnd, boolean linked, int orders) {}
    public record Order(long id, long customerId, String customerName, String status, long totalVnd, OffsetDateTime createdAt) {}
    public record Line(long productId, String productName, int qty, long unitPriceVnd) {}
    public record Item(long productId, int qty) {}

    private static final Map<String, Set<String>> NEXT = Map.of(
            "MOI", Set.of("DANG_GIAO", "HUY"),
            "DANG_GIAO", Set.of("DA_GIAO", "HUY"),
            "DA_GIAO", Set.of(),
            "HUY", Set.of());

    private final JdbcClient jdbc;

    public CatalogService(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    // ---- Sản phẩm ----
    public List<Product> products(String q) {
        String s = q == null ? "" : q.trim();
        String esc = s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return jdbc.sql("""
                SELECT id, name, unit, price_vnd, stock_qty FROM product
                WHERE lower(name) LIKE lower(:p) ESCAPE '\\' ORDER BY name LIMIT 200
                """)
                .param("p", "%" + esc + "%")
                .query((rs, i) -> new Product(rs.getLong("id"), rs.getString("name"), rs.getString("unit"),
                        rs.getLong("price_vnd"), rs.getInt("stock_qty")))
                .list();
    }

    public long createProduct(String name, String unit, long price, int stock) {
        return jdbc.sql("INSERT INTO product(name, unit, price_vnd, stock_qty) VALUES (:n, :u, :p, :s) RETURNING id")
                .param("n", name.trim()).param("u", unit.trim()).param("p", price).param("s", stock)
                .query(Long.class).single();
    }

    public boolean updateProduct(long id, String name, String unit, long price, int stock) {
        return jdbc.sql("UPDATE product SET name = :n, unit = :u, price_vnd = :p, stock_qty = :s, updated_at = now() WHERE id = :id")
                .param("n", name.trim()).param("u", unit.trim()).param("p", price).param("s", stock).param("id", id)
                .update() == 1;
    }

    // ---- Khách hàng ----
    public List<Customer> customers() {
        return jdbc.sql("""
                SELECT c.id, c.display_name, c.debt_vnd,
                       EXISTS (SELECT 1 FROM customer_link l WHERE l.customer_id = c.id) AS linked,
                       (SELECT count(*) FROM sales_order o WHERE o.customer_id = c.id) AS orders
                FROM customer c ORDER BY c.id DESC LIMIT 200
                """)
                .query((rs, i) -> new Customer(rs.getLong("id"), rs.getString("display_name"), rs.getLong("debt_vnd"),
                        rs.getBoolean("linked"), rs.getInt("orders")))
                .list();
    }

    public long createCustomer(String name) {
        return jdbc.sql("INSERT INTO customer(display_name) VALUES (:n) RETURNING id")
                .param("n", name.trim()).query(Long.class).single();
    }

    public boolean updateCustomer(long id, String name, Long debt) {
        return jdbc.sql("UPDATE customer SET display_name = :n, debt_vnd = COALESCE(CAST(:d AS BIGINT), debt_vnd) WHERE id = :id")
                .param("n", name.trim()).param("d", debt).param("id", id)
                .update() == 1;
    }

    // ---- Đơn hàng ----
    public List<Order> orders() {
        return jdbc.sql("""
                SELECT o.id, o.customer_id, c.display_name, o.status, o.total_vnd, o.created_at
                FROM sales_order o JOIN customer c ON c.id = o.customer_id
                ORDER BY o.id DESC LIMIT 100
                """)
                .query((rs, i) -> new Order(rs.getLong("id"), rs.getLong("customer_id"), rs.getString("display_name"),
                        rs.getString("status"), rs.getLong("total_vnd"), rs.getObject("created_at", OffsetDateTime.class)))
                .list();
    }

    public List<Line> lines(long orderId) {
        return jdbc.sql("""
                SELECT i.product_id, p.name, i.qty, i.unit_price_vnd FROM order_item i
                JOIN product p ON p.id = i.product_id WHERE i.order_id = :o ORDER BY i.id
                """)
                .param("o", orderId)
                .query((rs, i) -> new Line(rs.getLong("product_id"), rs.getString("name"), rs.getInt("qty"), rs.getLong("unit_price_vnd")))
                .list();
    }

    @Transactional
    public long createOrder(long customerId, List<Item> items) {
        boolean known = jdbc.sql("SELECT count(*) FROM customer WHERE id = :c").param("c", customerId).query(Integer.class).single() == 1;
        if (!known) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không có khách hàng này");
        }
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (Item it : items) {
            merged.merge(it.productId(), it.qty(), Integer::sum);
        }
        record Locked(long id, String name, long price, int stock) {}
        long total = 0;
        Map<Long, Locked> products = new LinkedHashMap<>();
        for (Map.Entry<Long, Integer> e : merged.entrySet()) {
            Locked p = jdbc.sql("SELECT id, name, price_vnd, stock_qty FROM product WHERE id = :id FOR UPDATE")
                    .param("id", e.getKey())
                    .query((rs, i) -> new Locked(rs.getLong("id"), rs.getString("name"), rs.getLong("price_vnd"), rs.getInt("stock_qty")))
                    .optional()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không có sản phẩm mã " + e.getKey()));
            if (p.stock() < e.getValue()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Không đủ tồn kho: " + p.name());
            }
            products.put(p.id(), p);
            total += p.price() * e.getValue();
        }
        long orderId = jdbc.sql("INSERT INTO sales_order(customer_id, status, total_vnd) VALUES (:c, 'MOI', :t) RETURNING id")
                .param("c", customerId).param("t", total).query(Long.class).single();
        for (Map.Entry<Long, Integer> e : merged.entrySet()) {
            Locked p = products.get(e.getKey());
            jdbc.sql("INSERT INTO order_item(order_id, product_id, qty, unit_price_vnd) VALUES (:o, :p, :q, :u)")
                    .param("o", orderId).param("p", p.id()).param("q", e.getValue()).param("u", p.price()).update();
            jdbc.sql("UPDATE product SET stock_qty = stock_qty - :q, updated_at = now() WHERE id = :p")
                    .param("q", e.getValue()).param("p", p.id()).update();
        }
        return orderId;
    }

    @Transactional
    public void changeStatus(long orderId, String to) {
        String cur = jdbc.sql("SELECT status FROM sales_order WHERE id = :id FOR UPDATE")
                .param("id", orderId).query(String.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có đơn này"));
        if (!NEXT.getOrDefault(cur, Set.of()).contains(to)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không chuyển được từ " + cur + " sang " + to);
        }
        jdbc.sql("UPDATE sales_order SET status = :s WHERE id = :id").param("s", to).param("id", orderId).update();
        if ("HUY".equals(to)) {
            jdbc.sql("""
                    UPDATE product p SET stock_qty = p.stock_qty + i.qty, updated_at = now()
                    FROM order_item i WHERE i.order_id = :o AND i.product_id = p.id
                    """).param("o", orderId).update();
        }
    }
}
