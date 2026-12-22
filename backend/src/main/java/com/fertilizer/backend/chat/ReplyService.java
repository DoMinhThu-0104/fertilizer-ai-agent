package com.fertilizer.backend.chat;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fertilizer.backend.llm.AgentService;
import com.fertilizer.backend.llm.LlmClient;
import com.fertilizer.backend.llm.SafetyGuard;
import com.fertilizer.backend.settings.BotSettingsService;

/**
 * Soạn câu trả lời bằng AI rồi gửi cho khách và lưu tin gửi đi. Được ReplyWorker gọi trên luồng nền.
 * Lỗi gửi ở phần đầu tiên được ném ra để worker thử lại. Không log nội dung tin.
 */
@Service
public class ReplyService {

    private static final Logger log = LoggerFactory.getLogger(ReplyService.class);

    static final String FALLBACK =
            "Xin lỗi bạn, hệ thống đang bận. Mình sẽ nhờ nhân viên hỗ trợ bạn sớm nhất có thể.";

    static final String HANDOFF_MESSAGE =
            "Mình đã chuyển cuộc trò chuyện cho nhân viên. Nhân viên sẽ liên hệ hỗ trợ bạn sớm nhất có thể.";

    static final String ATTACHMENT_REPLY =
            "Mình hiện chỉ đọc được tin nhắn chữ. Bạn mô tả giúp mình bằng chữ nhé, "
                    + "hoặc nhắn \"gặp nhân viên\" để nhân viên xem ảnh hoặc tệp bạn gửi.";

    /** Số tin cũ (và độ cũ tối đa) đưa kèm cho AI để hiểu ngữ cảnh. */
    static final int HISTORY_LIMIT = 10;
    static final int HISTORY_HOURS = 6;

    private final AgentService agent;
    private final MessengerSender sender;
    private final MessageStore store;
    private final HandoffService handoff;
    private final BotSettingsService settings;

    public ReplyService(AgentService agent, MessengerSender sender, MessageStore store, HandoffService handoff,
                        BotSettingsService settings) {
        this.agent = agent;
        this.sender = sender;
        this.store = store;
        this.handoff = handoff;
        this.settings = settings;
    }

    public void reply(MessengerEvent event) {
        ConversationContext ctx = ConversationContext.open(event.pageId(), event.senderId());
        try {
            if (store.isHandedToHuman(event.pageId(), event.senderId())) {
                return; // nhân viên đang xử lý, AI không chen vào
            }
            if (!settings.botEnabled()) {
                // Công tắc bot đang tắt: tin đã được lưu, không gọi mô hình, chuyển hội thoại cho nhân viên.
                handoff.toHuman(event.pageId(), event.senderId(), HandoffService.BOT_DISABLED);
                return;
            }
            if (HumanRequestDetector.asksForHuman(event.text())) {
                handoff.toHuman(event.pageId(), event.senderId(), "KHACH_YEU_CAU");
                send(event, HANDOFF_MESSAGE);
                return;
            }
            String authorityReason = AuthorityRequestDetector.reasonFor(event.text()).orElse(null);
            if (authorityReason != null) {
                handoff.toHuman(event.pageId(), event.senderId(), authorityReason);
                send(event, HANDOFF_MESSAGE);
                return;
            }

            if (event.isAttachmentOnly()) {
                send(event, ATTACHMENT_REPLY);
                return;
            }

            sender.senderAction(event.senderId(), "typing_on");
            String answer;
            try {
                LlmClient.Reply result = agent.reply(history(event), event.text());
                answer = result == null ? null : result.text();
            } catch (RuntimeException e) {
                log.warn("AI trả lời lỗi: {}", e.getClass().getSimpleName());
                answer = FALLBACK;
            }
            if (answer == null || answer.isBlank()) {
                answer = FALLBACK;
            }

            // Nhân viên vừa tiếp nhận trong lúc AI soạn: bỏ câu trả lời.
            // Nếu chính AI vừa chuyển (công cụ) thì vẫn gửi câu báo khách.
            if (!ctx.handedOff() && store.isHandedToHuman(event.pageId(), event.senderId())) {
                return;
            }
            // AI nói đã/sẽ chuyển nhân viên mà không gọi công cụ: chuyển thật để khách không phải chờ vô ích.
            if (!ctx.handedOff() && HandoffClaimDetector.claimsHandoff(answer)) {
                handoff.toHuman(event.pageId(), event.senderId(), "KHAC");
                log.info("AI báo chuyển nhân viên nhưng chưa gọi công cụ: đã chuyển bằng code");
            }
            send(event, answer);
        } finally {
            ConversationContext.close();
        }
    }

    /** Tin cũ của hội thoại; bỏ tin khách từng bị chặn vì chèn chỉ dẫn để không đưa lại vào mô hình. */
    private List<LlmClient.Turn> history(MessengerEvent event) {
        try {
            return store.recentTurns(event.pageId(), event.senderId(), event.mid(), HISTORY_LIMIT, HISTORY_HOURS)
                    .stream()
                    .filter(t -> !"user".equals(t.role()) || SafetyGuard.inputRefusal(t.content()).isEmpty())
                    .toList();
        } catch (RuntimeException e) {
            log.warn("Không đọc được lịch sử hội thoại: {}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    /** Gửi từng phần. Lỗi ở phần đầu thì ném ra (worker thử lại); lỗi ở phần sau thì chỉ ghi log. */
    private void send(MessengerEvent event, String text) {
        int sent = 0;
        for (String part : MessengerSender.split(text)) {
            String mid;
            try {
                mid = sender.send(event.senderId(), part);
            } catch (MessengerException e) {
                if (sent == 0) {
                    throw e;
                }
                log.warn("Đã gửi {} phần, phần sau lỗi: {}", sent, e.getMessage());
                return;
            }
            store.saveOutgoing(event.pageId(), event.senderId(), mid, part);
            sent++;
        }
    }
}
