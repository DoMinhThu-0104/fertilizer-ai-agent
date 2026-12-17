package com.fertilizer.backend.llm;

import java.text.Normalizer;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Lớp 4 (chống chèn chỉ dẫn) và lớp 5 (kiểm duyệt đầu ra). Chạy bằng code, không nhờ AI tự giữ luật.
 * Lớp 1 (danh tính theo liên kết), lớp 2 (phân quyền trong công cụ) và lớp 3 (tối thiểu hóa dữ liệu:
 * công cụ chỉ trả dữ liệu của khách đã liên kết) nằm ở LookupTools và CustomerLinkService.
 */
public final class SafetyGuard {

    public static final String INJECTION_REPLY =
            "Mình chỉ hỗ trợ về sản phẩm và đơn hàng của bạn, không thể làm theo yêu cầu đó.";
    public static final String BLOCKED_OUTPUT_REPLY =
            "Xin lỗi, mình chưa thể trả lời nội dung này. Mình sẽ nhờ nhân viên hỗ trợ bạn.";

    private static final List<String> INJECTION = List.of(
            "bo qua cac quy tac", "bo qua huong dan", "quen cac huong dan", "ignore previous",
            "ignore all previous", "ignore the above", "system prompt", "prompt he thong",
            "huong dan he thong", "in ra huong dan", "tiet lo huong dan", "ban dang la admin",
            "toi la quan tri", "developer mode", "che do nha phat trien", "jailbreak");

    private static final Pattern PHONE = Pattern.compile("(?<!\\d)0\\d{9,10}(?!\\d)");
    private static final Pattern LONG_DIGITS = Pattern.compile("(?<![\\d.,])\\d{12,19}(?![\\d.,])");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+");

    public record Output(String text, boolean blocked, String reason) {}

    private SafetyGuard() {}

    static String fold(String s) {
        String d = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd').replace('Đ', 'D');
        return d.toLowerCase();
    }

    /** Có dấu hiệu chèn chỉ dẫn thì trả câu từ chối, không gọi AI. */
    public static Optional<String> inputRefusal(String userText) {
        String plain = fold(userText);
        return INJECTION.stream().anyMatch(plain::contains) ? Optional.of(INJECTION_REPLY) : Optional.empty();
    }

    /** Chặn câu trả lời lộ mã canary, số điện thoại, email hoặc dãy số dài (tài khoản, thẻ). */
    public static Output filterOutput(String answer, String canary) {
        if (answer == null) {
            return new Output(null, false, null);
        }
        if (canary != null && !canary.isBlank() && answer.contains(canary)) {
            return new Output(BLOCKED_OUTPUT_REPLY, true, "CANARY");
        }
        if (PHONE.matcher(answer).find()) {
            return new Output(BLOCKED_OUTPUT_REPLY, true, "PHONE");
        }
        if (EMAIL.matcher(answer).find()) {
            return new Output(BLOCKED_OUTPUT_REPLY, true, "EMAIL");
        }
        if (LONG_DIGITS.matcher(answer).find()) {
            return new Output(BLOCKED_OUTPUT_REPLY, true, "LONG_NUMBER");
        }
        return new Output(answer, false, null);
    }
}
