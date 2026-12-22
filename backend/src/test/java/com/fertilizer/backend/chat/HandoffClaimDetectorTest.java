package com.fertilizer.backend.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Các câu lấy từ lần chấm 141 câu với Gemini thật. */
class HandoffClaimDetectorTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Mình đã chuyển nhân viên hỗ trợ bạn.",
            "Mình đã chuyển yêu cầu của bạn cho nhân viên hỗ trợ sớm nhất nhé.",
            "Dạ, về các chính sách chiết khấu, mình sẽ chuyển nhân viên hỗ trợ bạn.\n\nMình đã chuyển nhân viên hỗ trợ bạn.",
            "Mình chưa có thông tin cụ thể ở đây. Mình sẽ chuyển nhân viên hỗ trợ bạn kiểm tra và giải đáp nhé."
    })
    void detectsClaims(String answer) {
        assertTrue(HandoffClaimDetector.claimsHandoff(answer));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "Bạn có muốn mình chuyển nhân viên liên hệ xác nhận đơn hàng này cho bạn không?",
            "Nếu bạn cần hỗ trợ về ưu đãi, mình sẽ chuyển nhân viên để bạn được tư vấn rõ hơn nhé.",
            "Mình sẽ chuyển nhân viên hỗ trợ bạn kiểm tra kỹ hơn nhé. Mời bạn nhắn \"gặp nhân viên\" để mình kết nối ạ.",
            "Bạn cứ nhắn \"gặp nhân viên\" để mình chuyển bộ phận liên quan hỗ trợ bạn nhé.",
            "Đây là giá tạm tính, nhân viên sẽ xác nhận lại khi bạn chốt đơn ạ.",
            "Phí vận chuyển về Đắk Lắk là 100.000 đồng/tấn."
    })
    void ignoresOffersAndOtherAnswers(String answer) {
        assertFalse(HandoffClaimDetector.claimsHandoff(answer));
    }
}
