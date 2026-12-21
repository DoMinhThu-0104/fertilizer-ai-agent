package com.fertilizer.backend.chat;

import java.time.Instant;

/**
 * Một tin khách gửi đến Fanpage. Tin chỉ có tệp đính kèm (ảnh, video, tệp...) mang nội dung
 * bắt đầu bằng {@link #ATTACHMENT_PREFIX} để nhân viên vẫn thấy và bot trả lời câu cố định.
 */
public record MessengerEvent(String pageId, String senderId, String mid, String text, Instant sentAt) {

    public static final String ATTACHMENT_PREFIX = "[Tệp đính kèm: ";

    public static String attachmentText(String type) {
        return ATTACHMENT_PREFIX + (type == null || type.isBlank() ? "khác" : type) + "]";
    }

    public boolean isAttachmentOnly() {
        return text != null && text.startsWith(ATTACHMENT_PREFIX);
    }
}
