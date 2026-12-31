import { Table, Button, Tag, Empty } from 'antd'
import { thoiGian } from '../utils/formatters'

export default function BangCuocTroChuyen({ du_lieu, onMo, gon }) {
  const cot = [
    { title: 'Mã cuộc', dataIndex: 'phien', width: 110, render: (v) => <span className="so" style={{ color: '#6B7280' }}>{String(v).slice(0, 8)}</span> },
    { title: 'Lần cuối', dataIndex: 'lan_cuoi', width: 130, render: (v) => <span className="so">{thoiGian(v)}</span> },
    { title: 'Số tin', dataIndex: 'so_tin', width: 80, align: 'right', render: (v) => <span className="so">{v}</span> },
    { title: 'Đang trả lời', dataIndex: 'nhan_vien_nhan', width: 130, render: (v) => <Tag bordered={false} color={v ? 'green' : 'default'}>{v ? 'Nhân viên' : 'Bot'}</Tag> },
    { title: 'Cần nhân viên', dataIndex: 'can_ho_tro', render: (v) => (v ? <Tag bordered={false} color="orange">{v} yêu cầu chưa xử lý</Tag> : <span style={{ color: '#9CA3AF' }}>Không</span>) },
    { title: 'Thao tác', key: 'tt', width: 90, render: (_, r) => <Button size="small" onClick={() => onMo(r.phien)}>Xem</Button> },
  ]
  return <Table rowKey="phien" size="middle" columns={cot} dataSource={du_lieu} pagination={gon ? false : { pageSize: 12, hideOnSinglePage: true }}
    locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Chưa có cuộc trò chuyện nào" /> }} />
}
