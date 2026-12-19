package com.fertilizer.backend.approval;

import java.security.Principal;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/approvals")
public class ApprovalController {

    public record Decision(boolean approve, String note) {}

    private final ApprovalService approvals;

    public ApprovalController(ApprovalService approvals) {
        this.approvals = approvals;
    }

    @GetMapping
    public List<ApprovalService.Item> pending() {
        return approvals.pending();
    }

    /** Chỉ vai MANAGER (xem SecurityConfig). Người quyết định lấy từ phiên đăng nhập, không từ nội dung gửi lên. */
    @PostMapping("/{id}/decide")
    public ResponseEntity<Void> decide(@PathVariable long id, @RequestBody Decision d, Principal who) {
        return approvals.decide(id, d.approve(), who.getName(), d.note())
                ? ResponseEntity.ok().build() : ResponseEntity.status(409).build();
    }
}
