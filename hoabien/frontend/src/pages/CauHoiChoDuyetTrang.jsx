import { useState } from 'react'
import { Card, Table, Button, Space, Select, Empty, Tag, App } from 'antd'
import TieuDeTrang from '../components/TieuDeTrang'
import TrangThaiTag from '../components/TrangThaiTag'
import { useDuLieu } from '../hooks/DuLieuQuanTri'
import { api } from '../services/api'
import { thoiGian, tenLoai, TEN_TEP, TEN_DUNG_DE } from '../utils/formatters'

export default function CauHoiChoDuyetTrang() {
  const { cau_hoi_moi, cac_loai, ten_sp, thong_ke, dang_tai, tai } = useDuLieu()
  const [sua, datSua] = useState({})
  const { message } = App.useApp()
  const gia_tri = (r, k) => (sua[r.id] && sua[r.id][k] !== undefined ? sua[r.id][k] : r[k] || '')
  const dat = (r, k, v) => datSua({ ...sua, [r.id]: { ...sua[r.id], [k]: v } })
  const duyet = async (r, dua_vao) => {
    const kq = await api.duyet(r.id, gia_tri(r, 'loai'), gia_tri(r, 'ma_sp'), dua_vao)
    if (kq.loi) message.error(kq.loi); else message.success(dua_vao ? 'Đã đưa vào dữ liệu huấn luyện' : 'Đã bỏ câu hỏi')
    tai()
  }
  const the_so = Object.entries(thong_ke.file || {}).map(([tep, dem]) => (
    <Tag key={tep} bordered style={{ background: '#fff', padding: '3px 10px', fontSize: 12 }}>
      {TEN_TEP[tep] || tep}: {Object.entries(dem).map(([k, v]) => `${v} câu ${TEN_DUNG_DE[k] || k}`).join(', ') || 'chưa có'}
    </Tag>
  ))
  const cot = [
    { title: 'Lúc', dataIndex: 'luc', width: 110, render: (v) => <span className="so">{thoiGian(v)}</span> },
    { title: 'Câu khách hỏi', dataIndex: 'cau_hoi' },
    { title: 'Nhân viên trả lời', dataIndex: 'tra_loi_nhan_vien' },
    {
      title: 'Loại câu hỏi', key: 'loai', width: 190, render: (_, r) => r.trang_thai === 'chờ duyệt'
        ? <Select size="small" style={{ width: 175 }} value={gia_tri(r, 'loai')} onChange={(v) => dat(r, 'loai', v)} options={cac_loai.map((x) => ({ value: x, label: tenLoai(x) }))} />
        : tenLoai(r.loai),
    },
    {
      title: 'Sản phẩm', key: 'sp', width: 200, render: (_, r) => r.trang_thai === 'chờ duyệt'
        ? <Select size="small" style={{ width: 185 }} value={gia_tri(r, 'ma_sp')} onChange={(v) => dat(r, 'ma_sp', v)}
            options={[{ value: '', label: 'Không có' }, ...Object.entries(ten_sp).map(([m, t]) => ({ value: m, label: t }))]} />
        : (ten_sp[r.ma_sp] || 'Không có'),
    },
    { title: 'Trạng thái', dataIndex: 'trang_thai', width: 150, render: (v) => <TrangThaiTag value={v} /> },
    {
      title: 'Thao tác', key: 'tt', width: 150, render: (_, r) => r.trang_thai === 'chờ duyệt' && (
        <Space size={6}><Button size="small" type="primary" onClick={() => duyet(r, true)}>Đưa vào</Button><Button size="small" onClick={() => duyet(r, false)}>Bỏ</Button></Space>
      ),
    },
  ]
  return (
    <>
      <TieuDeTrang tieu_de="Câu hỏi chờ duyệt" mo_ta="Câu nhân viên đã trả lời thay bot. Duyệt để lần huấn luyện sau trên Colab mô hình học thêm" phai={the_so} />
      <Card styles={{ body: { padding: 0 } }} loading={dang_tai}>
        <Table rowKey="id" size="middle" columns={cot} dataSource={cau_hoi_moi} pagination={{ pageSize: 10, hideOnSinglePage: true }}
          locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Chưa có câu hỏi nào chờ duyệt" /> }} />
      </Card>
    </>
  )
}
