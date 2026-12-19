// DỮ LIỆU MẪU. Khi backend có API (A-xx), thay bằng fetch trong lib/api.ts.
export type Handoff = { id: string; customer: string; topic: string; reason: string; waitMin: number; sla: number; status: 'moi' | 'dang_xu_ly' | 'xong'; owner?: string; last: string };
export const handoffs: Handoff[] = [
  { id: 'H-1042', customer: 'Đại lý Hòa Phát (Cần Thơ)', topic: 'Công nợ', reason: 'Hỏi gia hạn nợ, vượt quyền bot', waitMin: 34, sla: 30, status: 'moi', last: 'Anh cho em gia hạn thêm 15 ngày được không?' },
  { id: 'H-1041', customer: 'Nguyễn Văn Tám', topic: 'Kỹ thuật', reason: 'Lúa vàng lá, ngoài thư viện tri thức', waitMin: 12, sla: 30, status: 'moi', last: 'Lá vàng từ chóp xuống, ruộng 3 công' },
  { id: 'H-1040', customer: 'Cửa hàng Ba Lùn', topic: 'Đơn hàng', reason: 'Đổi địa chỉ giao sau khi đã xuất kho', waitMin: 51, sla: 30, status: 'dang_xu_ly', owner: 'Lan (CSKH)', last: 'Giao qua Vĩnh Long giúp tôi' },
  { id: 'H-1039', customer: 'Trần Thị Mai', topic: 'Khiếu nại', reason: 'Từ khóa khiếu nại, hoàn tiền', waitMin: 8, sla: 15, status: 'moi', last: 'Bao bị rách, tôi muốn hoàn tiền' },
];
export type Approval = { id: string; kind: string; customer: string; detail: string; amount?: string; risk: 'thap' | 'trung_binh' | 'cao'; by: string; at: string };
export const approvals: Approval[] = [
  { id: 'P-311', kind: 'Chiết khấu', customer: 'Đại lý Hòa Phát', detail: 'Giảm 4% cho đơn NPK 16-16-8 (200 bao)', amount: '−6.400.000đ', risk: 'cao', by: 'Bot đề xuất', at: '08:12' },
  { id: 'P-310', kind: 'Chiến dịch', customer: 'Nhóm đại lý miền Tây', detail: 'Tin nhắn nhắc mua vụ Đông Xuân (1.240 người nhận)', risk: 'trung_binh', by: 'Bot đề xuất', at: '07:40' },
  { id: 'P-309', kind: 'Hủy đơn', customer: 'Lê Văn Hai', detail: 'Hủy đơn DH-8891 (đã thanh toán trước)', amount: '12.800.000đ', risk: 'trung_binh', by: 'Bot đề xuất', at: 'Hôm qua' },
];
export const customers = [
  { code: 'KH-0012', name: 'Đại lý Hòa Phát', linked: true, tier: 'Đại lý cấp 1', debt: 48_500_000, limit: 80_000_000, orders: 14, last: '2 giờ trước' },
  { code: 'KH-0031', name: 'Cửa hàng Ba Lùn', linked: true, tier: 'Đại lý cấp 2', debt: 9_200_000, limit: 20_000_000, orders: 6, last: 'Hôm qua' },
  { code: 'KH-0077', name: 'Nguyễn Văn Tám', linked: true, tier: 'Nông dân', debt: 0, limit: 0, orders: 2, last: '3 ngày trước' },
  { code: 'KH-0090', name: 'Trần Thị Mai', linked: false, tier: 'Chưa liên kết', debt: 0, limit: 0, orders: 0, last: '—' },
];
export const orders = [
  { id: 'DH-8902', date: '15/12', items: 'NPK 16-16-8 × 50 bao', total: 21_750_000, status: 'Đang giao' },
  { id: 'DH-8871', date: '08/12', items: 'Urê Cà Mau × 30 bao', total: 12_300_000, status: 'Đã giao' },
  { id: 'DH-8840', date: '29/11', items: 'Kali Đỏ × 20 bao', total: 9_800_000, status: 'Đã giao' },
];
export const products = [
  { name: 'NPK 16-16-8 (bao 50kg)', price: 435_000, stock: 1240 },
  { name: 'Urê Cà Mau (bao 50kg)', price: 410_000, stock: 86 },
  { name: 'Kali Đỏ (bao 50kg)', price: 490_000, stock: 0 },
];
export const kb = [
  { id: 'KB-21', title: 'Lúa vàng lá: thiếu đạm hay ngộ độc phèn?', status: 'Đã duyệt', cites: 38, updated: '10/12', stale: false },
  { id: 'KB-18', title: 'Liều bón NPK 16-16-8 cho lúa Đông Xuân', status: 'Đã duyệt', cites: 71, updated: '03/09', stale: true },
  { id: 'KB-05', title: 'Cách đọc nhãn hàm lượng N-P-K', status: 'Chờ duyệt', cites: 0, updated: '16/12', stale: false },
];
export const unanswered = ['bón phân cho sầu riêng ra hoa', 'phân hữu cơ vi sinh có đạt chuẩn VietGAP', 'trộn urê với vôi được không'];
export const audit = [
  { t: '08:41:07', who: 'Bot', act: 'REFUSED', what: 'Yêu cầu danh sách tất cả khách hàng', rule: 'R-ALL-CUSTOMERS', ref: 'msg 7f31' },
  { t: '08:39:50', who: 'Bot', act: 'TOOL_CALL', what: 'get_order_status(DH-8902)', rule: 'ĐÃ LIÊN KẾT KH-0012', ref: 'msg 7f2c' },
  { t: '08:12:03', who: 'Bot', act: 'PROPOSED', what: 'Chiết khấu 4% cho KH-0012', rule: 'CẦN DUYỆT', ref: 'P-311' },
  { t: '07:58:11', who: 'Thu (Admin)', act: 'APPROVED', what: 'Gia hạn nợ 7 ngày cho KH-0031', rule: 'Người duyệt: Thu', ref: 'P-308' },
  { t: '07:40:00', who: 'Bot', act: 'ESCALATED', what: 'Chuyển người: khiếu nại hoàn tiền', rule: 'R-COMPLAINT', ref: 'H-1039' },
];
export const week = [
  { d: 'T2', auto: 182, human: 24 }, { d: 'T3', auto: 205, human: 31 }, { d: 'T4', auto: 190, human: 19 },
  { d: 'T5', auto: 231, human: 28 }, { d: 'T6', auto: 244, human: 22 }, { d: 'T7', auto: 160, human: 15 }, { d: 'CN', auto: 98, human: 9 },
];
export const vnd = (n: number) => n.toLocaleString('vi-VN') + 'đ';
