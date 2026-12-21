package com.fertilizer.backend.lookup;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** TV-01: nhân viên xem nhu cầu bot đã ghi cho một hội thoại. Chưa có thì mọi trường là null. */
@RestController
@RequestMapping("/api/conversations")
public class NeedController {

    private final LookupService lookup;

    public NeedController(LookupService lookup) {
        this.lookup = lookup;
    }

    @GetMapping("/{id}/need")
    public LookupService.Need need(@PathVariable long id) {
        return lookup.needForConversation(id).orElse(new LookupService.Need(null, null, null, null, null));
    }
}
