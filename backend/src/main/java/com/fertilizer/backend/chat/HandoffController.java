package com.fertilizer.backend.chat;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API cho nhân viên: hàng chờ, lịch sử hội thoại, trả lời khách qua Messenger (CHAT-01), trả về AI. */
@RestController
@RequestMapping("/api")
public class HandoffController {

    public record ReplyRequest(@NotBlank @Size(max = 1900) String text) {}

    /** notifyCustomer bỏ trống = không nhắn khách (giữ hành vi cũ cho client chưa gửi body). */
    public record ReturnRequest(Boolean notifyCustomer) {}

    private final HandoffService handoff;

    public HandoffController(HandoffService handoff) {
        this.handoff = handoff;
    }

    @GetMapping("/handoffs")
    public List<HandoffService.HandoffItem> waiting() {
        return handoff.waiting();
    }

    @GetMapping("/conversations")
    public List<HandoffService.ConversationItem> conversations(@RequestParam(defaultValue = "50") int limit) {
        return handoff.conversations(limit);
    }

    @PostMapping("/conversations/{id}/takeover")
    public ResponseEntity<Void> takeOver(@PathVariable long id, Authentication authentication) {
        return handoff.takeOver(id, authentication.getName())
                ? ResponseEntity.ok().build() : ResponseEntity.status(HttpStatus.CONFLICT).build();
    }

    @PostMapping("/conversations/{id}/retry")
    public Map<String, Object> retry(@PathVariable long id, Authentication authentication) {
        return Map.of("requeued", handoff.retryFailed(id, authentication.getName()));
    }

    @GetMapping("/conversations/{id}/messages")
    public List<HandoffService.MessageItem> messages(@PathVariable long id) {
        return handoff.history(id);
    }

    @PostMapping("/handoffs/{id}/reply")
    public ResponseEntity<Map<String, Object>> reply(
            @PathVariable long id,
            @Valid @RequestBody ReplyRequest req,
            Authentication authentication) {
        try {
            String messageId = handoff.replyAsStaff(id, req.text(), authentication.getName());
            return ResponseEntity.ok(Map.of("ok", true, "messageId", messageId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        } catch (MessengerException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
                    "error", "Không gửi được qua Messenger (" + e.getMessage()
                            + "). Lưu ý quy tắc cửa sổ 24 giờ của Meta — tin đã được lưu tạm trong hội thoại."));
        }
    }

    @PostMapping("/handoffs/{id}/return-to-ai")
    public ResponseEntity<Map<String, Object>> returnToAi(
            @PathVariable long id,
            @RequestBody(required = false) ReturnRequest req,
            Authentication authentication) {
        boolean notify = req != null && Boolean.TRUE.equals(req.notifyCustomer());
        HandoffService.ReturnResult r = handoff.returnToAi(id, authentication.getName(), notify);
        return r.returned()
                ? ResponseEntity.ok(Map.of("ok", true, "notified", r.notified()))
                : ResponseEntity.notFound().build();
    }
}
