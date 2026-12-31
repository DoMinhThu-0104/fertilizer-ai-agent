import { Typography, Space } from 'antd'

export default function TieuDeTrang({ tieu_de, mo_ta, phai }) {
  return (
    <div style={{ display: 'flex', alignItems: 'flex-end', justifyContent: 'space-between', gap: 16, marginBottom: 20 }}>
      <div>
        <Typography.Title level={4} style={{ margin: 0, fontWeight: 700 }}>{tieu_de}</Typography.Title>
        {mo_ta && <Typography.Text type="secondary">{mo_ta}</Typography.Text>}
      </div>
      {phai && <Space>{phai}</Space>}
    </div>
  )
}
