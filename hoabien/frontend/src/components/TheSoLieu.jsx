import { Card, Typography } from 'antd'

export default function TheSoLieu({ nhan, so, ghi_chu, mau }) {
  return (
    <Card size="small" styles={{ body: { padding: '16px 18px' } }}>
      <Typography.Text type="secondary" style={{ fontSize: 13, fontWeight: 500 }}>{nhan}</Typography.Text>
      <div className="so" style={{ fontSize: 28, fontWeight: 700, lineHeight: '36px', marginTop: 4, color: mau || '#111827' }}>{so}</div>
      {ghi_chu && <Typography.Text type="secondary" style={{ fontSize: 12 }}>{ghi_chu}</Typography.Text>}
    </Card>
  )
}
