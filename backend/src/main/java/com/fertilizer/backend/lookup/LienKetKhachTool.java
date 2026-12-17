package com.fertilizer.backend.lookup;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fertilizer.backend.chat.ConversationContext;
import com.fertilizer.backend.llm.LlmTool;

/** Liên kết tài khoản Messenger với hồ sơ khách bằng mã một lần. Danh tính lấy từ hội thoại. */
@Component
public class LienKetKhachTool implements LlmTool {
    private final CustomerLinkService links;

    public LienKetKhachTool(CustomerLinkService links) { this.links = links; }

    @Override public String name() { return "lien_ket_khach"; }

    @Override public String description() {
        return "Liên kết tài khoản Messenger với hồ sơ khách khi khách gửi mã liên kết 8 ký tự do nhân viên cấp.";
    }

    @Override public Map<String, Object> parameters() {
        return Map.of("type", "object",
                "properties", Map.of("ma", Map.of("type", "string")),
                "required", List.of("ma"));
    }

    @Override public String execute(Map<String, Object> args) {
        var ctx = ConversationContext.current();
        if (ctx.isEmpty()) { return "Không có hội thoại."; }
        Object raw = args == null ? null : args.get("ma");
        return switch (links.redeem(ctx.get().pageId(), ctx.get().senderId(), raw == null ? null : raw.toString())) {
            case LINKED -> "Liên kết thành công. Báo khách có thể hỏi đơn hàng và công nợ của mình.";
            case INVALID -> "Mã không đúng hoặc đã hết hạn. Báo khách kiểm tra lại mã hoặc liên hệ nhân viên.";
            case LOCKED -> "Nhập sai quá nhiều lần. Báo khách thử lại sau 15 phút hoặc liên hệ nhân viên.";
        };
    }
}
