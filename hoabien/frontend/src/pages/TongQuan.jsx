import { useState } from 'react'
import { Row, Col, Card, Table, Typography, Tag, Empty } from 'antd'
import { Link } from 'react-router-dom'
import TheSoLieu from '../components/TheSoLieu'
import TieuDeTrang from '../components/TieuDeTrang'
import BangCanNhanVien from '../components/BangCanNhanVien'
import BangCuocTroChuyen from '../components/BangCuocTroChuyen'
import CuocTroChuyen from '../components/CuocTroChuyen'
import { useDuLieu } from '../hooks/DuLieuQuanTri'
import { thoiGian, tenTinhHuong, nguonGon } from '../utils/formatters'

export default function TongQuan() {
  const { phien, ho_tro, don_nhap, cau_hoi_moi, tin_nhan, dang_tai, tai } = useDuLieu()
  const [mo, datMo] = useState(null)
  const chua = ho_tro.filter((r) => r.trang_thai === 'chưa xử lý')
  const cho_xac_nhan = don_nhap.filter((r) => r.trang_thai === 'chờ xác nhận')
  const cho_duyet = cau_hoi_moi.filter((r) => r.trang_thai === 'chờ duyệt')
  const tin_mo_hinh = tin_nhan.filter((r) => r.khach && r.nguon !== 'nhân viên').slice(0, 6)

  return (
    <>
      <TieuDeTrang tieu_de="Tổng quan" mo_ta="Việc cần làm hôm nay và cách mô hình tự huấn luyện đang trả lời khách" />
      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col span={6}><TheSoLieu nhan="Cuộc trò chuyện" so={phien.length} ghi_chu="Gần đây" /></Col>
        <Col span={6}><TheSoLieu nhan="Cần nhân viên xử lý" so={chua.length} mau={chua.length ? '#B45309' : undefined} ghi_chu="Chưa xử lý" /></Col>
        <Col span={6}><TheSoLieu nhan="Đơn nháp" so={cho_xac_nhan.length} ghi_chu="Chờ nhân viên xác nhận" /></Col>
        <Col span={6}><TheSoLieu nhan="Câu hỏi chờ duyệt" so={cho_duyet.length} ghi_chu="Cho lần huấn luyện sau" /></Col>
      </Row>
      <Card title="Cần nhân viên xử lý" extra={<Link to="/admin/can-nhan-vien">Xem tất cả</Link>} style={{ marginBottom: 16 }} styles={{ body: { padding: 0 } }} loading={dang_tai}>
        <BangCanNhanVien gon du_lieu={[...chua, ...ho_tro.filter((r) => r.trang_thai !== 'chưa xử lý')].slice(0, 5)} onMo={datMo} onDoi={tai} />
      </Card>
      <Row gutter={16}>
        <Col span={24} style={{ marginBottom: 16 }}>
          <Card title="Cuộc trò chuyện gần đây" extra={<Link to="/admin/cuoc-tro-chuyen">Xem tất cả</Link>} styles={{ body: { padding: 0 } }} loading={dang_tai}>
            <BangCuocTroChuyen gon du_lieu={phien.slice(0, 6)} onMo={datMo} />
          </Card>
        </Col>
        <Col span={24}>
          <Card title="Câu trả lời gần đây của mô hình" styles={{ body: { padding: 0 } }} loading={dang_tai}>
            <Table rowKey={(r, i) => i} size="middle" pagination={false} dataSource={tin_mo_hinh}
              locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Chưa có câu trả lời" /> }}
              columns={[
                { title: 'Khách hỏi', dataIndex: 'khach', ellipsis: true },
                { title: 'Tình huống', dataIndex: 'tinh_huong', width: 210, render: (v) => tenTinhHuong(v) },
                { title: 'Nguồn câu trả lời', dataIndex: 'nguon', width: 260, render: (v) => nguonGon(v) },
                { title: 'Độ tin', dataIndex: 'do_tin', width: 90, align: 'right', render: (v) => <span className="so">{v === null || v === undefined ? '' : Math.round(v * 100) + '%'}</span> },
              ]} />
          </Card>
        </Col>
      </Row>
      <CuocTroChuyen phien={mo} onClose={() => datMo(null)} onDoi={tai} />
    </>
  )
}
