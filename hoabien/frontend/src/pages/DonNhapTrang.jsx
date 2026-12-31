import { Card, Table, Button, Space, Empty, Typography, Popconfirm } from 'antd'
import TieuDeTrang from '../components/TieuDeTrang'
import TrangThaiTag from '../components/TrangThaiTag'
import { useDuLieu } from '../hooks/DuLieuQuanTri'
import { api } from '../services/api'
import { thoiGian, vnd } from '../utils/formatters'

export default function DonNhapTrang() {
  const { don_nhap, dang_tai, tai } = useDuLieu()
  const doi = async (r, tt) => { await api.doiTrangThai('don_nhap', r.id, tt); tai() }
  const cot = [
    { title: 'Số', dataIndex: 'id', width: 60, render: (v) => <span className="so">#{v}</span> },
    { title: 'Lúc', dataIndex: 'luc', width: 120, render: (v) => <span className="so">{thoiGian(v)}</span> },
    { title: 'Sản phẩm', dataIndex: 'ten_sp', width: 160 },
    { title: 'Số tấn', dataIndex: 'so_tan', width: 80, align: 'right', render: (v) => <span className="so">{Number(v).toLocaleString('vi-VN')}</span> },
    { title: 'Đơn giá', dataIndex: 'don_gia', width: 120, align: 'right', render: (v) => <span className="so">{vnd(v)}</span> },
    { title: 'Tổng tiền', dataIndex: 'tong', width: 130, align: 'right', render: (v) => <span className="so" style={{ fontWeight: 600 }}>{vnd(v)}</span> },
    { title: 'Khách', key: 'k', width: 140, render: (_, r) => <div><div style={{ fontWeight: 500 }}>{r.ten_khach}</div><Typography.Text type="secondary" className="so" style={{ fontSize: 12, whiteSpace: 'nowrap' }}>{r.sdt}</Typography.Text></div> },
    { title: 'Địa chỉ giao', dataIndex: 'dia_chi', width: 170 },
    { title: 'Trạng thái', dataIndex: 'trang_thai', width: 130, render: (v) => <TrangThaiTag value={v} /> },
    {
      title: 'Thao tác', key: 'tt', width: 190, render: (_, r) => r.trang_thai === 'chờ xác nhận' && (
        <Space size={6}>
          <Button size="small" type="primary" onClick={() => doi(r, 'đã xác nhận')}>Xác nhận</Button>
          <Popconfirm title="Huỷ đơn nháp này?" okText="Huỷ đơn" cancelText="Không" onConfirm={() => doi(r, 'huỷ')}><Button size="small">Huỷ</Button></Popconfirm>
        </Space>
      ),
    },
  ]
  return (
    <>
      <TieuDeTrang tieu_de="Đơn nháp" mo_ta="Đơn khách chốt qua trợ lý, nhân viên gọi xác nhận trước khi giao. Chưa thanh toán, chưa giao hàng" />
      <Card styles={{ body: { padding: 0 } }} loading={dang_tai}>
        <Table rowKey="id" size="middle" scroll={{ x: 1250 }} columns={cot} dataSource={don_nhap} pagination={{ pageSize: 10, hideOnSinglePage: true }}
          locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Chưa có đơn nháp nào. Đơn xuất hiện khi khách chốt đơn trên trang chat" /> }} />
      </Card>
    </>
  )
}
