package com.fertilizer.backend.catalog;

import java.security.Principal;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fertilizer.backend.audit.AuditLog;

/**
 * Sản phẩm, khách hàng, đơn hàng. Thêm/sửa sản phẩm và sửa khách chỉ vai MANAGER (xem SecurityConfig);
 * người thao tác lấy từ phiên đăng nhập và được ghi vào nhật ký (không ghi số công nợ).
 */
@RestController
@RequestMapping("/api")
public class CatalogController {

    public record ProductBody(@NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 20) String unit,
                              @Min(0) @Max(100_000_000_000L) long priceVnd, @Min(0) @Max(1_000_000) int stockQty) {}
    public record CustomerBody(@NotBlank @Size(max = 120) String displayName, @Min(0) @Max(100_000_000_000L) Long debtVnd) {}
    public record ItemBody(@Min(1) long productId, @Min(1) @Max(10_000) int qty) {}
    public record OrderBody(@Min(1) long customerId, @NotEmpty @Size(max = 50) @Valid List<ItemBody> items) {}
    public record StatusBody(@NotBlank String status) {}

    private final CatalogService catalog;
    private final AuditLog audit;

    public CatalogController(CatalogService catalog, AuditLog audit) {
        this.catalog = catalog;
        this.audit = audit;
    }

    @GetMapping("/products")
    public List<CatalogService.Product> products(@RequestParam(defaultValue = "") String q) {
        return catalog.products(q.length() > 60 ? q.substring(0, 60) : q);
    }

    @PostMapping("/products")
    public Map<String, Object> createProduct(@RequestBody @Valid ProductBody b, Principal who) {
        long id = catalog.createProduct(b.name(), b.unit(), b.priceVnd(), b.stockQty());
        audit.record(who.getName(), "PRODUCT_CREATED", "product:" + id, b.name());
        return Map.of("id", id);
    }

    @PostMapping("/products/{id}/update")
    public Map<String, Object> updateProduct(@PathVariable long id, @RequestBody @Valid ProductBody b, Principal who) {
        if (!catalog.updateProduct(id, b.name(), b.unit(), b.priceVnd(), b.stockQty())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có sản phẩm này");
        }
        audit.record(who.getName(), "PRODUCT_UPDATED", "product:" + id, null);
        return Map.of("id", id);
    }

    @GetMapping("/customers")
    public List<CatalogService.Customer> customers() {
        return catalog.customers();
    }

    @PostMapping("/customers")
    public Map<String, Object> createCustomer(@RequestBody @Valid CustomerBody b, Principal who) {
        long id = catalog.createCustomer(b.displayName());
        audit.record(who.getName(), "CUSTOMER_CREATED", "customer:" + id, null);
        return Map.of("id", id);
    }

    @PostMapping("/customers/{id}/update")
    public Map<String, Object> updateCustomer(@PathVariable long id, @RequestBody @Valid CustomerBody b, Principal who) {
        if (!catalog.updateCustomer(id, b.displayName(), b.debtVnd())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có khách này");
        }
        audit.record(who.getName(), "CUSTOMER_UPDATED", "customer:" + id, null);
        return Map.of("id", id);
    }

    @GetMapping("/orders")
    public List<CatalogService.Order> orders() {
        return catalog.orders();
    }

    @GetMapping("/orders/{id}/lines")
    public List<CatalogService.Line> lines(@PathVariable long id) {
        return catalog.lines(id);
    }

    @PostMapping("/orders")
    public Map<String, Object> createOrder(@RequestBody @Valid OrderBody b, Principal who) {
        long id = catalog.createOrder(b.customerId(),
                b.items().stream().map(i -> new CatalogService.Item(i.productId(), i.qty())).toList());
        audit.record(who.getName(), "ORDER_CREATED", "order:" + id, null);
        return Map.of("id", id);
    }

    @PostMapping("/orders/{id}/status")
    public Map<String, Object> status(@PathVariable long id, @RequestBody @Valid StatusBody b, Principal who) {
        catalog.changeStatus(id, b.status());
        audit.record(who.getName(), "ORDER_STATUS", "order:" + id, b.status());
        return Map.of("id", id, "status", b.status());
    }
}
