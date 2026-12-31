import { useEffect, useState } from 'react'
import { Card, Table, Row, Col, Alert, Typography } from 'antd'
import TieuDeTrang from '../components/TieuDeTrang'
import TheSoLieu from '../components/TheSoLieu'
import { api } from '../services/api'

export default function MayChuMcpTrang() {
  const [d, dat] = useState(null)
  const [loi, datLoi] = useState('')
  useEffect(() => { api.mcp().then((x) => (x.loi ? datLoi(x.loi) : dat(x))).catch((e) => datLoi(e.message)) }, [])
  return (
    <>
      <TieuDeTrang tieu_de="Máy chủ MCP" mo_ta="Các công cụ và tài nguyên mô hình HoaBien cung cấp cho backend Spring Boot và trang chat, đọc trực tiếp bằng tools/list và resources/list" />
      {loi && <Alert type="error" showIcon message={loi} style={{ marginBottom: 16 }} />}
      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col span={8}><TheSoLieu nhan="Địa chỉ máy chủ" so={<span style={{ fontSize: 16 }}>{d?.dia_chi || '...'}</span>} /></Col>
        <Col span={8}><TheSoLieu nhan="Công cụ" so={d ? d.cong_cu.length : '...'} /></Col>
        <Col span={8}><TheSoLieu nhan="Tài nguyên" so={d ? d.tai_nguyen.length : '...'} /></Col>
      </Row>
      <Card title="Công cụ" style={{ marginBottom: 16 }} styles={{ body: { padding: 0 } }} loading={!d && !loi}>
        <Table rowKey="ten" size="middle" pagination={false} dataSource={d?.cong_cu || []}
          columns={[{ title: 'Tên công cụ', dataIndex: 'ten', width: 260, render: (v) => <Typography.Text code>{v}</Typography.Text> }, { title: 'Việc công cụ làm', dataIndex: 'mo_ta' }]} />
      </Card>
      <Card title="Tài nguyên" styles={{ body: { padding: 0 } }} loading={!d && !loi}>
        <Table rowKey="uri" size="middle" pagination={false} dataSource={d?.tai_nguyen || []}
          columns={[{ title: 'Địa chỉ', dataIndex: 'uri', width: 320, render: (v) => <Typography.Text code>{v}</Typography.Text> }, { title: 'Nội dung', dataIndex: 'mo_ta' }]} />
      </Card>
    </>
  )
}
