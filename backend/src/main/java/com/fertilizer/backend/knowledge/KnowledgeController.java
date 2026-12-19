package com.fertilizer.backend.knowledge;

import java.security.Principal;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fertilizer.backend.audit.AuditLog;

/** FE-08: xem tri thức (mọi người đã đăng nhập); thêm/sửa/xóa chỉ vai MANAGER (xem SecurityConfig). Mọi thay đổi ghi nhật ký. */
@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    public record Body(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 2000) String body) {}

    private final KnowledgeService knowledge;
    private final AuditLog audit;

    public KnowledgeController(KnowledgeService knowledge, AuditLog audit) {
        this.knowledge = knowledge;
        this.audit = audit;
    }

    @GetMapping
    public List<KnowledgeService.Item> list() {
        return knowledge.list();
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody @Valid Body b, Principal who) {
        long id = knowledge.create(b.title(), b.body(), who.getName());
        audit.record(who.getName(), "KNOWLEDGE_CREATED", "knowledge:" + id, null);
        return Map.of("id", id);
    }

    @PostMapping("/{id}/update")
    public Map<String, Object> update(@PathVariable long id, @RequestBody @Valid Body b, Principal who) {
        if (!knowledge.update(id, b.title(), b.body(), who.getName())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có bài này");
        }
        audit.record(who.getName(), "KNOWLEDGE_UPDATED", "knowledge:" + id, null);
        return Map.of("id", id);
    }

    @PostMapping("/{id}/delete")
    public Map<String, Object> delete(@PathVariable long id, Principal who) {
        if (!knowledge.delete(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có bài này");
        }
        audit.record(who.getName(), "KNOWLEDGE_DELETED", "knowledge:" + id, null);
        return Map.of("id", id);
    }
}
