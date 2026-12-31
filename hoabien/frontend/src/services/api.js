// Mọi lời gọi tới backend Python. Backend gọi tiếp các công cụ MCP của HoaBien.
// Trang quản trị dùng đăng nhập Basic của trình duyệt nên chỉ cần gửi kèm cookie và thông tin đăng nhập cùng nguồn.
async function goi(duong, du_lieu = {}) {
  const r = await fetch(duong, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    credentials: 'same-origin',
    body: JSON.stringify(du_lieu),
  })
  if (r.status === 401) throw new Error('Cần đăng nhập trang quản trị')
  if (!r.ok) throw new Error('Lỗi máy chủ ' + r.status)
  return r.json()
}

export const api = {
  // trang chat của khách
  hoi: (cau_hoi, phien) => goi('/chat', { cau_hoi, phien }),
  tinMoi: (phien, sau_id) => goi('/api/tin_moi', { phien, sau_id }),
  // trang quản trị
  quanTri: () => goi('/api/quan_tri'),
  cacPhien: () => goi('/api/cac_phien'),
  xemPhien: (phien) => goi('/api/xem_phien', { phien }),
  nhan: (phien, nhan) => goi('/api/nhan', { phien, nhan }),
  nhanVienGui: (phien, noi_dung) => goi('/api/nhan_vien_gui', { phien, noi_dung }),
  doiTrangThai: (bang, id, trang_thai) => goi('/api/trang_thai', { bang, id, trang_thai }),
  doiGia: (ma_sp, gia) => goi('/api/doi_gia', { ma_sp, gia }),
  cauHoiMoi: () => goi('/api/cau_hoi_moi'),
  duyet: (id, loai, ma_sp, dua_vao) => goi('/api/duyet', { id, loai, ma_sp, dua_vao }),
  thongKe: () => goi('/api/thong_ke'),
  mcp: () => goi('/api/mcp'),
}
