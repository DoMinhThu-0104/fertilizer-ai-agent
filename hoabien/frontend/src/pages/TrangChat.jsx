import { useEffect, useMemo, useRef, useState } from 'react'
import { Input, Button, Typography, Tag } from 'antd'
import { SendOutlined } from '@ant-design/icons'
import { api } from '../services/api'

const GOI_Y = ['Giá phân gà bột Nhật bao nhiêu', 'Độ ẩm bao nhiêu', 'Có giao tận nơi không', 'SAMPLE 60 có giấy lưu hành không', 'Cho em gặp nhân viên']

export default function TrangChat() {
  const phien = useMemo(() => (crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random()), [])
  const [tin, datTin] = useState([{ ai: 'HoaBien', noi_dung: 'Dạ em chào anh chị ạ. Mình đang cần loại phân nào, bón cho cây gì ạ?' }])
  const [cau, datCau] = useState('')
  const [dang_gui, datDangGui] = useState(false)
  const sau_id = useRef(0)
  const cuon = useRef(null)
  const them = (x) => datTin((ds) => [...ds, x])

  useEffect(() => { if (cuon.current) cuon.current.scrollTop = cuon.current.scrollHeight }, [tin])
  useEffect(() => {
    const t = setInterval(async () => {
      try {
        const d = await api.tinMoi(phien, sau_id.current)
        ;(d.tin || []).forEach((x) => { sau_id.current = Math.max(sau_id.current, x.id); them({ ai: 'Nhân viên', noi_dung: x.ai }) })
      } catch (e) { /* bỏ qua khi mất mạng tạm thời */ }
    }, 3000)
    return () => clearInterval(t)
  }, [phien])

  const hoi = async (t) => {
    const q = (t ?? cau).trim(); if (!q || dang_gui) return
    datCau(''); them({ khach: true, noi_dung: q }); datDangGui(true)
    try {
      const d = await api.hoi(q, phien)
      if (d.id_tin) sau_id.current = Math.max(sau_id.current, d.id_tin)
      if (d.nhan_vien_dang_nhan) them({ he_thong: true, noi_dung: 'Nhân viên đang hỗ trợ, anh chị chờ tin trả lời nhé.' })
      else them({ ai: 'HoaBien', noi_dung: d.tra_loi, nguon: d.nguon, media: d.media || [] })
    } catch (e) {
      them({ he_thong: true, noi_dung: 'Không gửi được, anh chị thử lại sau ạ.' })
    } finally { datDangGui(false) }
  }

  return (
    <div style={{ minHeight: '100vh', background: '#F9FAFB', display: 'flex', justifyContent: 'center', padding: '32px 16px' }}>
      <div style={{ width: '100%', maxWidth: 760 }}>
        <div style={{ background: '#fff', border: '1px solid #E5E7EB', borderRadius: 8, overflow: 'hidden' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '14px 20px', borderBottom: '1px solid #E5E7EB' }}>
            <div style={{ width: 36, height: 36, borderRadius: 6, background: '#15803D', color: '#fff', fontWeight: 700, display: 'grid', placeItems: 'center' }}>HB</div>
            <div>
              <div style={{ fontWeight: 700, fontSize: 16 }}>HoaBien</div>
              <Typography.Text type="secondary" style={{ fontSize: 13 }}>Trợ lý tư vấn phân bón hữu cơ, mô hình tự huấn luyện</Typography.Text>
            </div>
            <Tag bordered={false} color="green" style={{ marginLeft: 'auto', fontWeight: 500 }}>Đang trực tuyến</Tag>
          </div>
          <div ref={cuon} className="chat-cuon" style={{ height: 480, overflow: 'auto', padding: '16px 20px', background: '#FCFCFD' }}>
            {tin.map((x, i) => <BongTin key={i} x={x} />)}
            {dang_gui && <div style={{ color: '#9CA3AF', fontSize: 13, marginTop: 6 }}>HoaBien đang trả lời...</div>}
          </div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, padding: '12px 20px 0' }}>
            {GOI_Y.map((g) => <Button key={g} size="small" onClick={() => hoi(g)}>{g}</Button>)}
          </div>
          <div style={{ display: 'flex', gap: 8, padding: '12px 20px 16px' }}>
            <Input size="large" value={cau} onChange={(e) => datCau(e.target.value)} onPressEnter={() => hoi()} placeholder="Nhập câu hỏi, ví dụ: giá phân gà bột Nhật bao nhiêu" />
            <Button size="large" type="primary" icon={<SendOutlined />} onClick={() => hoi()} loading={dang_gui}>Gửi</Button>
          </div>
        </div>
        <div style={{ textAlign: 'center', marginTop: 12, color: '#6B7280', fontSize: 13 }}>
          Bản demo đồ án, đơn đặt ở đây chỉ là đơn nháp · <a href="/admin">Trang quản trị</a>
        </div>
      </div>
    </div>
  )
}

function BongTin({ x }) {
  if (x.he_thong) return <div style={{ textAlign: 'center', margin: '10px 0' }}><Tag bordered={false}>{x.noi_dung}</Tag></div>
  const khach = x.khach
  const nhan_vien = x.ai === 'Nhân viên'
  return (
    <div style={{ display: 'flex', justifyContent: khach ? 'flex-end' : 'flex-start', margin: '8px 0' }}>
      <div style={{
        maxWidth: '80%', padding: '9px 13px', borderRadius: 8, whiteSpace: 'pre-wrap', lineHeight: 1.55,
        background: khach ? '#15803D' : nhan_vien ? '#F0FDF4' : '#fff', color: khach ? '#fff' : '#111827',
        border: khach ? 'none' : `1px solid ${nhan_vien ? '#BBF7D0' : '#E5E7EB'}`,
      }}>
        {!khach && <div style={{ fontSize: 12, fontWeight: 600, color: '#15803D', marginBottom: 2 }}>{x.ai}</div>}
        {x.noi_dung}
        {(x.media || []).map((m, i) => <img key={i} src={m.url} alt={m.mo_ta} style={{ display: 'block', maxWidth: 300, marginTop: 8, borderRadius: 6, border: '1px solid #E5E7EB' }} />)}
        {x.nguon && <div style={{ marginTop: 6 }}><Tag bordered={false} style={{ fontSize: 11, marginInlineEnd: 0 }}>{x.nguon.charAt(0).toUpperCase() + x.nguon.slice(1)}</Tag></div>}
      </div>
    </div>
  )
}
