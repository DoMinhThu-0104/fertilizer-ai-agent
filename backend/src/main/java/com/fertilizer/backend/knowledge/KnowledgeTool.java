package com.fertilizer.backend.knowledge;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.fertilizer.backend.audit.AuditLog;
import com.fertilizer.backend.chat.ConversationContext;
import com.fertilizer.backend.llm.LlmTool;

/** Công cụ cho bot tra kiến thức kỹ thuật đã được quản lý nhập. Nội dung chỉ đi vào cuộc gọi qua kết quả công cụ. */
@Component
public class KnowledgeTool implements LlmTool {

    private final KnowledgeService knowledge;
    private final AuditLog audit;

    public KnowledgeTool(KnowledgeService knowledge, AuditLog audit) {
        this.knowledge = knowledge;
        this.audit = audit;
    }

    @Override public String name() { return "tra_cuu_kien_thuc"; }

    @Override public String description() {
        return "Tra kiến thức kỹ thuật (cách dùng, liều lượng, lưu ý) do doanh nghiệp đã nhập, theo từ khóa. "
                + "Chỉ trả lời theo đúng nội dung trong kết quả; không có kết quả thì nói chưa có thông tin và chuyển nhân viên.";
    }

    @Override public Map<String, Object> parameters() {
        return Map.of("type", "object",
                "properties", Map.of("tu_khoa", Map.of("type", "string")),
                "required", List.of("tu_khoa"));
    }

    @Override public String execute(Map<String, Object> args) {
        Object q = args == null ? null : args.get("tu_khoa");
        List<KnowledgeService.Item> found = knowledge.search(q == null ? null : q.toString());
        String actor = ConversationContext.current().map(c -> c.pageId() + ":" + c.senderId()).orElse("unknown");
        audit.record(actor, "TRA_KIEN_THUC", null, found.size() + " kết quả");
        if (found.isEmpty()) {
            return "Chưa có thông tin trong dữ liệu. Nói rõ là chưa có thông tin và chuyển nhân viên hỗ trợ khách.";
        }
        return found.stream().map(i -> i.title() + ": " + i.body()).collect(Collectors.joining("\n---\n"));
    }
}
