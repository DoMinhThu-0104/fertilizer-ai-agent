import { Table, Button, Space, Typography, Empty } from 'antd'
import TrangThaiTag from './TrangThaiTag'
import { thoiGian, tenTinhHuong } from '../utils/formatters'
import { api } from '../services/api'

export default function BangCanNhanVien({ du_lieu, onMo, onDoi, gon }) {
  const xong = async (r) => { await api.doiTrangThai('ho_tro', r.id, 'đã xử lý'); onDoi() }
  const cot = [
    { title: 'Lúc', dataIndex: 'luc', width: 120, render: (v) => <span className="so">{thoiGian(v)}</span> },
    { title: 'Câu khách hỏi', dataIndex: 'cau_hoi', ellipsis: true },
    { title: 'Lý do', dataIndex: 'ly_do', width: 190, render: (v) => tenTinhHuong(v) },
    { title: 'Trạng thái', dataIndex: 'trang_thai', width: 120, render: (v) => <TrangThaiTag value={v} /> },
    {
      title: 'Thao tác', key: 'tt', width: gon ? 210 : 230, render: (_, r) => (
        <Space size={6}>
          <Button size="small" onClick={() => onMo(r.phien)}>Mở cuộc trò chuyện</Button>
          {r.trang_thai === 'chưa xử lý' && <Button size="small" type="primary" onClick={() => xong(r)}>Đã xử lý</Button>}
        </Space>
      ),
    },
  ]
  return <Table rowKey="id" size="middle" columns={cot} dataSource={du_lieu} pagination={gon ? false : { pageSize: 10, hideOnSinglePage: true }}
    locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Không có yêu cầu nào cần nhân viên" /> }} />
}
