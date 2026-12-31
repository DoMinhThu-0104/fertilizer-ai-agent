import { useState } from 'react'
import { Card, Segmented } from 'antd'
import TieuDeTrang from '../components/TieuDeTrang'
import BangCuocTroChuyen from '../components/BangCuocTroChuyen'
import CuocTroChuyen from '../components/CuocTroChuyen'
import { useDuLieu } from '../hooks/DuLieuQuanTri'

export default function CuocTroChuyenTrang() {
  const { phien, dang_tai, tai } = useDuLieu()
  const [mo, datMo] = useState(null)
  const [loc, datLoc] = useState('Tất cả')
  const ds = phien.filter((r) => loc === 'Tất cả' || (loc === 'Nhân viên đang nhận' ? r.nhan_vien_nhan : loc === 'Cần nhân viên' ? r.can_ho_tro : !r.nhan_vien_nhan))
  return (
    <>
      <TieuDeTrang tieu_de="Cuộc trò chuyện" mo_ta="Mọi cuộc trò chuyện của khách với trợ lý, nhân viên có thể nhận cuộc và trả lời thay bot"
        phai={<Segmented options={['Tất cả', 'Bot đang trả lời', 'Nhân viên đang nhận', 'Cần nhân viên']} value={loc} onChange={datLoc} />} />
      <Card styles={{ body: { padding: 0 } }} loading={dang_tai}><BangCuocTroChuyen du_lieu={ds} onMo={datMo} /></Card>
      <CuocTroChuyen phien={mo} onClose={() => datMo(null)} onDoi={tai} />
    </>
  )
}
