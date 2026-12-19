package com.fertilizer.backend.stats;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * FE-07: GET /api/stats cho mọi người đã đăng nhập (STAFF, MANAGER).
 * Hai trường của quản lý (pendingApprovals, pendingAccounts) chỉ có trong phản hồi khi vai là MANAGER;
 * với STAFF thì bỏ hẳn, không trả 0.
 */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final StatsService stats;

    public StatsController(StatsService stats) {
        this.stats = stats;
    }

    @GetMapping
    public Map<String, Object> stats(Authentication authentication) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ordersByStatus", stats.ordersByStatus());
        body.put("lowStockThreshold", StatsService.LOW_STOCK_THRESHOLD);
        body.put("lowStock", stats.lowStock());
        body.put("openHandoffs", stats.openHandoffs());
        boolean manager = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_MANAGER".equals(a.getAuthority()));
        if (manager) {
            body.put("pendingApprovals", stats.pendingApprovals());
            body.put("pendingAccounts", stats.pendingAccounts());
        }
        return body;
    }
}
