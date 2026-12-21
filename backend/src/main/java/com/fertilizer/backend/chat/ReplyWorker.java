package com.fertilizer.backend.chat;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.LongSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Lấy các tin khách đang chờ trong database và trả lời, chạy trên luồng nền.
 * Lỗi thì thử lại giãn dần; hết lượt thì đánh dấu FAILED. Không log nội dung tin nhắn.
 *
 * <p>Để chạy được trên gói miễn phí (Neon tự ngủ khi không có truy vấn), worker không quét
 * database mỗi giây mãi mãi: webhook vừa lưu tin thì "đánh thức" worker ({@link IncomingMessageSaved}),
 * worker quét mỗi giây trong {@code reply.active-window-ms}, ngoài khoảng đó chỉ quét mỗi
 * {@code reply.idle-poll-ms} để nhặt tin thử lại hoặc tin sót. Đặt idle-poll-ms = poll-ms để quét liên tục như cũ.
 */
@Component
@ConditionalOnProperty(name = "reply.worker.enabled", havingValue = "true", matchIfMissing = true)
public class ReplyWorker {

    private static final Logger log = LoggerFactory.getLogger(ReplyWorker.class);

    private final ReplyQueue queue;
    private final ReplyService replies;
    private final Executor executor;
    private final int batchSize;
    private final int maxAttempts;
    private final int maxAgeHours;
    private final long idlePollMs;
    private final long activeWindowMs;
    private final LongSupplier clock;

    private volatile long activeUntil;
    private volatile long lastPollAt = Long.MIN_VALUE; // quét ngay lần đầu để nhặt tin còn sót khi khởi động

    /** Dùng cho test: luôn quét mỗi lượt như trước. */
    ReplyWorker(ReplyQueue queue, ReplyService replies, Executor executor,
                int batchSize, int maxAttempts, int maxAgeHours) {
        this(queue, replies, executor, batchSize, maxAttempts, maxAgeHours, 0, 0, System::currentTimeMillis);
    }

    @Autowired
    public ReplyWorker(
            ReplyQueue queue,
            ReplyService replies,
            @Qualifier("applicationTaskExecutor") Executor executor,
            @Value("${reply.batch-size:10}") int batchSize,
            @Value("${reply.max-attempts:5}") int maxAttempts,
            @Value("${reply.max-age-hours:20}") int maxAgeHours,
            @Value("${reply.idle-poll-ms:1000}") long idlePollMs,
            @Value("${reply.active-window-ms:120000}") long activeWindowMs) {
        this(queue, replies, executor, batchSize, maxAttempts, maxAgeHours, idlePollMs, activeWindowMs,
                System::currentTimeMillis);
    }

    ReplyWorker(ReplyQueue queue, ReplyService replies, Executor executor, int batchSize, int maxAttempts,
                int maxAgeHours, long idlePollMs, long activeWindowMs, LongSupplier clock) {
        this.idlePollMs = idlePollMs;
        this.activeWindowMs = activeWindowMs;
        this.clock = clock;
        this.queue = queue;
        this.replies = replies;
        this.executor = executor;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.maxAgeHours = maxAgeHours;
    }

    /** Webhook vừa lưu tin mới: quét dày trong một lúc. */
    @EventListener
    public void onIncoming(IncomingMessageSaved event) {
        activeUntil = clock.getAsLong() + activeWindowMs;
        lastPollAt = Long.MIN_VALUE;
    }

    @Scheduled(fixedDelayString = "${reply.poll-ms:1000}")
    public void tick() {
        long now = clock.getAsLong();
        boolean active = now < activeUntil;
        if (active || lastPollAt == Long.MIN_VALUE || now - lastPollAt >= idlePollMs) {
            lastPollAt = now;
            poll();
        }
    }

    void poll() {
        try {
            int swept = queue.sweep(maxAttempts, maxAgeHours);
            if (swept > 0) {
                log.warn("Hàng đợi trả lời: bỏ {} tin (quá hạn hoặc hết lượt thử)", swept);
            }
            List<ReplyQueue.ReplyJob> jobs = queue.claim(batchSize);
            if (!jobs.isEmpty()) {
                activeUntil = clock.getAsLong() + activeWindowMs; // còn việc (tin thử lại, tin kế tiếp): quét tiếp
            }
            for (ReplyQueue.ReplyJob job : jobs) {
                try {
                    executor.execute(() -> run(job));
                } catch (RejectedExecutionException e) {
                    queue.markRetry(job.id(), job.attempts(), "qua tai");
                }
            }
        } catch (RuntimeException e) {
            // Lỗi database tạm thời: lần quét sau thử lại, không làm dừng bộ lập lịch.
            log.warn("Hàng đợi trả lời: lỗi khi quét: {}", e.getClass().getSimpleName());
        }
    }

    void run(ReplyQueue.ReplyJob job) {
        try {
            replies.reply(job.event());
            queue.markDone(job.id());
        } catch (RuntimeException e) {
            String error = e instanceof MessengerException ? e.getMessage() : e.getClass().getSimpleName();
            log.warn("Trả lời tin {} thất bại (lần {}): {}", job.id(), job.attempts(), error);
            if (job.attempts() >= maxAttempts) {
                queue.markFailed(job.id(), error);
            } else {
                queue.markRetry(job.id(), job.attempts(), error);
            }
        }
    }
}
