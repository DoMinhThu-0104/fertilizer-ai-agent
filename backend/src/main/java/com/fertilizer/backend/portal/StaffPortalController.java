package com.fertilizer.backend.portal;

import java.security.Principal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fertilizer.backend.audit.AuditLog;

/**
 * Cổng khách ở chế độ nhân viên xem thử. Chỉ GET, chỉ vai STAFF trở lên (xem SecurityConfig).
 * Mỗi lần xem dữ liệu một khách ghi nhật ký: ai xem khách nào (không ghi số công nợ).
 */
@RestController
@RequestMapping("/api/portal")
public class StaffPortalController {

    private final StaffPortalService portal;
    private final AuditLog audit;

    public StaffPortalController(StaffPortalService portal, AuditLog audit) {
        this.portal = portal;
        this.audit = audit;
    }

    @GetMapping("/customers")
    public List<StaffPortalService.CustomerRef> customers(@RequestParam(defaultValue = "") String q) {
        return portal.customers(q.length() > 60 ? q.substring(0, 60) : q);
    }

    @GetMapping("/customers/{id}")
    public StaffPortalService.PortalView view(@PathVariable long id, Principal who) {
        StaffPortalService.PortalView v = portal.view(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có khách này"));
        audit.record(who.getName(), "PORTAL_VIEWED", "customer:" + id, null);
        return v;
    }
}
