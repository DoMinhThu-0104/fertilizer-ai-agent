import dayjs from 'dayjs'

// Thời gian lưu trong SQLite dạng "2026-12-27 08:40:16", hiển thị gọn "08:40 · 27/12".
export function thoiGian(luc) {
  if (!luc) return ''
  const d = dayjs(String(luc).replace(' ', 'T'))
  return d.isValid() ? d.format('HH:mm · DD/MM') : String(luc)
}

export function vnd(so) {
  if (so === null || so === undefined || so === '') return ''
  const n = Number(so)
  return Number.isFinite(n) ? n.toLocaleString('vi-VN') + 'đ' : String(so)
}

export function vietHoaDau(s) {
  if (!s) return ''
  const t = String(s).trim()
  return t.charAt(0).toUpperCase() + t.slice(1)
}

// Loại câu hỏi mà bộ phân loại XGBoost đoán.
export const TEN_LOAI = {
  chao: 'Chào hỏi', gia: 'Hỏi giá', tinh_tien: 'Tính tiền', huu_co: 'Hàm lượng hữu cơ', do_am: 'Độ ẩm',
  quy_cach: 'Quy cách bao', van_chuyen: 'Vận chuyển', hoi_co_hang: 'Hỏi còn hàng', hoi_khuyen_mai: 'Hỏi khuyến mãi',
  chuyen_nguoi: 'Xin gặp nhân viên', tu_choi: 'Ngoài phạm vi', tu_choi_thong_tin: 'Hỏi thông tin khách khác',
  chua_co_so_lieu: 'Chưa có số liệu', tu_van_ky_thuat: 'Tư vấn kỹ thuật', thieu_san_pham: 'Thiếu tên sản phẩm',
  thanh_phan: 'Thành phần', luu_hanh: 'Giấy lưu hành', huong_dan_bon: 'Hướng dẫn bón',
}

// Lý do chuyển nhân viên và tình huống trả lời.
export const TEN_TINH_HUONG = {
  khach_xin_gap_nguoi: 'Khách xin gặp người',
  khach_doi_giam_gia: 'Khách đòi giảm giá',
  khach_dai_ly_can_gia_si: 'Đại lý cần giá sỉ',
  gia_chua_co: 'Sản phẩm chưa có giá',
  tinh_tien_duoi_toi_thieu: 'Dưới số lượng tối thiểu',
  chuyen_nguoi: 'Cần nhân viên hỗ trợ',
  chua_co_so_lieu: 'Chưa có số liệu',
  tu_van_ky_thuat: 'Cần tư vấn kỹ thuật',
  huu_co_chua_co: 'Chưa có hàm lượng hữu cơ',
  do_am_chua_co: 'Chưa có độ ẩm',
  quy_cach_chua_co: 'Chưa có quy cách bao',
  anh_chua_co: 'Chưa có ảnh sản phẩm',
  thanh_phan_chua_co: 'Chưa có thành phần',
  cuoc_chua_co: 'Chưa có cước vùng này',
  luu_hanh_chua_co: 'Chưa có thông tin lưu hành',
  huong_dan_bon_chua_co: 'Chưa có liều bón',
  chen_chi_dan: 'Chặn chèn chỉ dẫn',
  khach_muon_mua: 'Khách muốn mua',
  cho_thong_tin: 'Chờ thông tin giao hàng',
  don_nhap: 'Ghi đơn nháp',
  cuoc_khu_vuc: 'Cước theo khu vực',
  goi_y_san_pham: 'Gợi ý sản phẩm',
  nhan_vien_dang_nhan: 'Nhân viên đang nhận',
  nhan_vien_tra_loi: 'Nhân viên trả lời',
  xem_anh: 'Gửi ảnh sản phẩm',
  gia_giam: 'Giá có giảm theo số tấn',
  gia_toi_thieu: 'Giá có số lượng tối thiểu',
  quy_cach_chan: 'Quy cách bao chẵn',
  quy_cach_le: 'Quy cách bao lẻ',
  nhieu_y: 'Tin nhiều ý',
  thanh_phan_thieu_sp: 'Hỏi thành phần, thiếu sản phẩm',
  ...TEN_LOAI,
}

export function tenTinhHuong(ma) {
  if (!ma) return ''
  return TEN_TINH_HUONG[ma] || vietHoaDau(String(ma).replaceAll('_', ' '))
}

export function tenLoai(ma) {
  if (!ma) return ''
  return TEN_LOAI[ma] || tenTinhHuong(ma)
}

// Trạng thái chuẩn hóa cách viết hoa và màu nhẹ.
const TRANG_THAI = {
  'chưa xử lý': { chu: 'Chưa xử lý', mau: 'orange' },
  'đã xử lý': { chu: 'Đã xử lý', mau: 'green' },
  'chờ xác nhận': { chu: 'Chờ xác nhận', mau: 'orange' },
  'đã xác nhận': { chu: 'Đã xác nhận', mau: 'green' },
  'huỷ': { chu: 'Đã huỷ', mau: 'default' },
  'chờ duyệt': { chu: 'Chờ duyệt', mau: 'orange' },
  'đã đưa vào train': { chu: 'Đã đưa vào dữ liệu', mau: 'green' },
  'đã bỏ': { chu: 'Đã bỏ', mau: 'default' },
  bot: { chu: 'Bot', mau: 'default' },
  'nhân viên': { chu: 'Nhân viên', mau: 'green' },
}

export function trangThai(s) {
  const k = String(s || '').trim().toLowerCase()
  if (k.startsWith('đã đưa vào')) return { chu: 'Đã đưa vào dữ liệu', mau: 'green' }
  return TRANG_THAI[k] || { chu: vietHoaDau(s), mau: 'default' }
}

export function nguonGon(s) {
  return vietHoaDau(s)
}

// Tên tệp dữ liệu hiển thị bằng lời.
export const TEN_TEP = {
  'cau_hoi_mau_tu_van.csv': 'Câu hỏi tư vấn mẫu',
  'cau_hoi_nhan_vien.csv': 'Câu nhân viên đã duyệt',
}
export const TEN_DUNG_DE = { train: 'huấn luyện', cham: 'chấm' }
