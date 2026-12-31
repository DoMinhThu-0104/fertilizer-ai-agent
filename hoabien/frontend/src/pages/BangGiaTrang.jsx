import { useState } from 'react'
import { Card, Table, Input, Button, Space, App, Typography } from 'antd'
import TieuDeTrang from '../components/TieuDeTrang'
import { useDuLieu } from '../hooks/DuLieuQuanTri'
import { api } from '../services/api'

export default function BangGiaTrang() {
  const { san_pham, dang_tai, tai } = useDuLieu()
  const [sua, datSua] = useState({})
  const { message } = App.useApp()
  const luu = async (r) => {
    const kq = await api.doiGia(r.ma_sp, sua[r.ma_sp] ?? r.gia_chu)
    if (kq.loi) message.error('Không lưu được: ' + kq.loi)
    else { message.success('Đã lưu giá mới của ' + r.ten); datSua({ ...sua, [r.ma_sp]: undefined }); tai() }
  }
  const cot = [
    { title: 'Mã', dataIndex: 'ma_sp', width: 70, render: (v) => <span className="so" style={{ color: '#6B7280' }}>{v}</span> },
    { title: 'Sản phẩm', dataIndex: 'ten', width: 220, render: (v) => <span style={{ fontWeight: 500 }}>{v}</span> },
    { title: 'Giá một tấn', dataIndex: 'gia', width: 130, align: 'right', render: (v) => <span className="so">{v}</span> },
    { title: 'Giảm giá', dataIndex: 'giam', width: 200, render: (v) => v || <Typography.Text type="secondary">Không</Typography.Text> },
    { title: 'Bán từ', dataIndex: 'toi_thieu', width: 80, render: (v) => (v ? v + ' tấn' : '') },
    {
      title: 'Sửa giá', key: 's', render: (_, r) => (
        <Space.Compact style={{ width: '100%' }}>
          <Input value={sua[r.ma_sp] ?? r.gia_chu} onChange={(e) => datSua({ ...sua, [r.ma_sp]: e.target.value })} />
          <Button type={sua[r.ma_sp] !== undefined ? 'primary' : 'default'} onClick={() => luu(r)}>Lưu</Button>
        </Space.Compact>
      ),
    },
  ]
  return (
    <>
      <TieuDeTrang tieu_de="Bảng giá" mo_ta="Sửa xong bấm Lưu là trợ lý dùng giá mới ngay, không cần huấn luyện lại mô hình" />
      <Card styles={{ body: { padding: 0 } }} loading={dang_tai}>
        <Table rowKey="ma_sp" size="middle" columns={cot} dataSource={san_pham} pagination={false} />
      </Card>
    </>
  )
}
