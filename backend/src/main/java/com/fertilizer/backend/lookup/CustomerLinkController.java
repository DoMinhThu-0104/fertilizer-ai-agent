package com.fertilizer.backend.lookup;

import java.security.Principal;
import java.util.Map;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customers")
public class CustomerLinkController {

    private final CustomerLinkService links;

    public CustomerLinkController(CustomerLinkService links) {
        this.links = links;
    }

    /** Nhân viên cấp mã sau khi đã xác minh khách ngoài kênh (gọi điện, gặp trực tiếp). */
    @PostMapping("/{id}/link-code")
    public Map<String, Object> issue(@PathVariable long id, Principal staff) {
        String code = links.issueCode(id, staff == null ? "staff" : staff.getName());
        return Map.of("code", code, "expiresInMinutes", CustomerLinkService.TTL_MINUTES);
    }
}
