package com.fertilizer.backend.chat;

/** Sự kiện: webhook vừa lưu {@code count} tin mới của khách vào hàng đợi trả lời. */
public record IncomingMessageSaved(int count) {}
