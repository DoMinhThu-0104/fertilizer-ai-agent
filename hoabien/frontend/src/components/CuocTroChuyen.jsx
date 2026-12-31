import { useEffect, useRef, useState } from 'react'
import { Drawer, Button, Input, Space, Tag, Typography, Empty, App } from 'antd'
import { api } from '../services/api'
import { thoiGian } from '../utils/formatters'

// Ngăn kéo xem lại một cuộc trò chuyện: nhân viên nhận cuộc, trả lời khách, trả cho bot.
export default function CuocTroChuyen({ phien, onClose, onDoi }) {
  const [du_lieu, dat] = useState(null)
  const [noi_dung, datNoiDung] = useState('')
  const cuon = useRef(null)
  const { message } = App.useApp()

  const tai = async () => {
    if (!phien) return
    try { dat(await api.xemPhien(phien)) } catch (e) { message.error(e.message) }
  }
  useEffect(() => {
    dat(null); tai()
    const t = setInterval(tai, 3000)
    return () => clearInterval(t)
  }, [phien])
  useEffect(() => { if (cuon.current) cuon.current.scrollTop = cuon.current.scrollHeight }, [du_lieu])

  const nhan = async (gia_tri) => { await api.nhan(phien, gia_tri); await tai(); onDoi && onDoi() }
  const gui = async () => {
    const t = noi_dung.trim(); if (!t) return
    await api.nhanVienGui(phien, t); datNoiDung(''); await tai(); onDoi && onDoi()
  }

  const dang_nhan = du_lieu?.nhan_vien_nhan
  return (
    <Drawer open={!!phien} onClose={onClose} width={560} destroyOnClose
      title={<Space>Cuộc trò chuyện <Typography.Text type="secondary" className="so">{phien?.slice(0, 8)}</Typography.Text>
        {du_lieu && <Tag bordered={false} color={dang_nhan ? 'green' : 'default'}>{dang_nhan ? 'Nhân viên đang nhận' : 'Bot đang trả lời'}</Tag>}</Space>}
      extra={dang_nhan
        ? <Button onClick={() => nhan(false)}>Trả cho bot</Button>
        : <Button type="primary" onClick={() => nhan(true)}>Nhận cuộc này</Button>}
      footer={<Space.Compact style={{ width: '100%' }}>
        <Input value={noi_dung} onChange={(e) => datNoiDung(e.target.value)} onPressEnter={gui} placeholder="Nhân viên trả lời khách" disabled={!dang_nhan} />
        <Button type="primary" onClick={gui} disabled={!dang_nhan}>Gửi cho khách</Button>
      </Space.Compact>}>
      <div ref={cuon} className="chat-cuon" style={{ height: '100%', overflow: 'auto' }}>
        {!du_lieu?.tin?.length && <Empty description="Chưa có tin nhắn" />}
        {(du_lieu?.tin || []).map((x, i) => (
          <div key={i} style={{ marginBottom: 14 }}>
            {x.khach && <Dong ben="phai" ten="Khách" noi_dung={x.khach} luc={x.luc} />}
            {x.ai && <Dong ben="trai" ten={x.nguon === 'nhân viên' ? 'Nhân viên' : 'HoaBien'} noi_dung={x.ai} nhan_vien={x.nguon === 'nhân viên'} />}
          </div>
        ))}
      </div>
    </Drawer>
  )
}

function Dong({ ben, ten, noi_dung, luc, nhan_vien }) {
  const phai = ben === 'phai'
  return (
    <div style={{ display: 'flex', justifyContent: phai ? 'flex-end' : 'flex-start', marginTop: 6 }}>
      <div style={{
        maxWidth: '82%', padding: '8px 12px', borderRadius: 8, whiteSpace: 'pre-wrap', lineHeight: 1.55,
        background: phai ? '#15803D' : nhan_vien ? '#F0FDF4' : '#F9FAFB', color: phai ? '#fff' : '#111827',
        border: phai ? 'none' : '1px solid #E5E7EB',
      }}>
        <div style={{ fontSize: 12, fontWeight: 600, opacity: 0.8, marginBottom: 2 }}>{ten}{luc ? ' · ' + thoiGian(luc) : ''}</div>
        {noi_dung}
      </div>
    </div>
  )
}
