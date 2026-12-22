package com.fertilizer.backend.chat;

import java.util.regex.Pattern;

/**
 * Nhận ra câu trả lời của AI nói rằng đã (hoặc sẽ) chuyển nhân viên. AI đôi khi nói vậy mà không gọi
 * công cụ chuyen_nhan_vien, khách sẽ chờ trong khi không nhân viên nào biết; ReplyService dùng lớp này
 * để chuyển thật. Câu hỏi lại ("bạn có muốn mình chuyển nhân viên không?") và câu có điều kiện thì bỏ qua.
 */
public final class HandoffClaimDetector {

    private static final Pattern SENTENCE = Pattern.compile("[^.!?\\n]+[.!?]?");
    private static final Pattern STAFF = Pattern.compile("\\b(?:nhan vien|tu van vien)\\b");
    private static final Pattern DONE = Pattern.compile("\\bda (?:duoc )?chuyen\\b");
    private static final Pattern PROMISE = Pattern.compile("\\b(?:minh|em) (?:se|xin phep) chuyen\\b");
    private static final Pattern CONDITION = Pattern.compile("\\b(?:neu|khi)\\b");

    private HandoffClaimDetector() {}

    public static boolean claimsHandoff(String answer) {
        if (answer == null || answer.isBlank()) {
            return false;
        }
        String plain = HumanRequestDetector.fold(answer);
        // Bot đang mời khách tự nhắn "gặp nhân viên" thì lời "sẽ chuyển" còn chờ khách, chưa phải lời hứa.
        boolean waitsForCustomer = plain.contains("gap nhan vien");
        return SENTENCE.matcher(plain).results()
                .map(m -> m.group())
                .filter(s -> !s.endsWith("?") && STAFF.matcher(s).find() && !CONDITION.matcher(s).find())
                .anyMatch(s -> DONE.matcher(s).find() || (!waitsForCustomer && PROMISE.matcher(s).find()));
    }
}
