import { useState } from 'react'
import { Card, Segmented } from 'antd'
import TieuDeTrang from '../components/TieuDeTrang'
import BangCanNhanVien from '../components/BangCanNhanVien'
import CuocTroChuyen from '../components/CuocTroChuyen'
import { useDuLieu } from '../hooks/DuLieuQuanTri'

export default function CanNhanVienTrang() {
  const { ho_tro, dang_tai, tai } = useDuLieu()
  const [mo, datMo] = useState(null)
  const [loc, datLoc] = useState('Chưa xử lý')
  const ds = ho_tro.filter((r) => loc === 'Tất cả' || (loc === 'Chưa xử lý' ? r.trang_thai === 'chưa xử lý' : r.trang_thai !== 'chưa xử lý'))
  return (
    <>
      <TieuDeTrang tieu_de="Cần nhân viên xử lý" mo_ta="Các câu mô hình không chắc hoặc vượt quyền nên chuyển cho nhân viên"
        phai={<Segmented options={['Chưa xử lý', 'Đã xử lý', 'Tất cả']} value={loc} onChange={datLoc} />} />
      <Card styles={{ body: { padding: 0 } }} loading={dang_tai}><BangCanNhanVien du_lieu={ds} onMo={datMo} onDoi={tai} /></Card>
      <CuocTroChuyen phien={mo} onClose={() => datMo(null)} onDoi={tai} />
    </>
  )
}
