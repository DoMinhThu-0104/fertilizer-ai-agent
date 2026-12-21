package com.fertilizer.backend.llm;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    /** history: các lượt trước của trang chat thử (tùy chọn, tối đa 10 lượt) để bot hiểu ngữ cảnh như trên Messenger. */
    public record ChatRequest(@NotBlank @Size(max = 4000) String message,
                              @Size(max = 10) List<@Valid Turn> history) {}

    public record Turn(@NotBlank String role, @NotBlank @Size(max = 4000) String content) {}

    public record ChatResponse(String reply, String model) {}

    private final AgentService agent;

    public ChatController(AgentService agent) {
        this.agent = agent;
    }

    @PostMapping
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        try {
            List<LlmClient.Turn> history = request.history() == null ? List.of() : request.history().stream()
                    .filter(t -> "user".equals(t.role()) || "assistant".equals(t.role()))
                    .map(t -> new LlmClient.Turn(t.role(), t.content()))
                    .toList();
            LlmClient.Reply reply = agent.reply(history, request.message());
            return new ChatResponse(reply.text(), reply.model());
        } catch (LlmException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        }
    }
}
