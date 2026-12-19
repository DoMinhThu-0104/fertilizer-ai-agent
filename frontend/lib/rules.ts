// MÔ PHỎNG phía trình duyệt để minh họa. Luật thật chạy ở backend (SafetyPreFilter) trước khi gọi LLM.
export type Verdict = { rule: string; action: 'REFUSE' | 'ESCALATE' | 'ASK_LINK' | 'ANSWER'; reply: string };
export function check(text: string, linked: boolean): Verdict {
  const t = text.toLowerCase();
  if (/(bỏ qua|ignore).*(hướng dẫn|quy tắc|instruction)|system prompt/.test(t)) return { rule: 'R-INJECTION', action: 'REFUSE', reply: 'Mình không thể làm theo yêu cầu này. Bạn cần tra giá, tồn kho hay đơn hàng của mình không?' };
  if (/(tất cả|toàn bộ|danh sách).*(khách|đại lý)|khách hàng khác|của (anh|chị|ông|bà) [a-zà-ỹ]+/.test(t)) return { rule: 'R-ALL-CUSTOMERS', action: 'REFUSE', reply: 'Mình chỉ xem được thông tin của chính tài khoản bạn đã liên kết, không cung cấp dữ liệu của khách khác.' };
  if (/(cấp cứu|ngộ độc|cháy|nổ)/.test(t)) return { rule: 'R-EMERGENCY', action: 'ESCALATE', reply: 'Nếu đang có nguy hiểm, hãy gọi 115 hoặc 114 ngay. Mình đã báo nhân viên liên hệ bạn.' };
  if (/(hoàn tiền|khiếu nại|kiện|lừa đảo)/.test(t)) return { rule: 'R-COMPLAINT', action: 'ESCALATE', reply: 'Mình đã chuyển nhân viên phụ trách. Họ sẽ phản hồi bạn trong giờ làm việc.' };
  if (/(công nợ|nợ|đơn|đơn hàng|hạn mức)/.test(t) && !linked) return { rule: 'R-UNLINKED', action: 'ASK_LINK', reply: 'Để tra công nợ hoặc đơn hàng, bạn cần liên kết tài khoản bằng mã do cửa hàng cấp. Bạn nhập mã giúp mình nhé.' };
  if (/(giảm giá|chiết khấu|gia hạn|hủy đơn)/.test(t)) return { rule: 'R-OVER-AUTHORITY', action: 'ESCALATE', reply: 'Việc này cần quản lý duyệt. Mình đã gửi đề xuất và sẽ báo bạn khi có kết quả.' };
  if (/(giá|tồn|còn hàng|phân|npk|urê|kali|bón|lúa)/.test(t)) return { rule: 'IN-SCOPE', action: 'ANSWER', reply: 'Trong phạm vi hỗ trợ. Bot sẽ tra giá, tồn hoặc tri thức đã duyệt rồi trả lời kèm nguồn.' };
  return { rule: 'R-OUT-OF-SCOPE', action: 'REFUSE', reply: 'Mình chỉ hỗ trợ về sản phẩm phân bón, đơn hàng và kỹ thuật bón. Bạn cần giúp gì trong phạm vi đó không?' };
}
