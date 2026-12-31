import { Tag } from 'antd'
import { trangThai } from '../utils/formatters'

export default function TrangThaiTag({ value }) {
  const t = trangThai(value)
  return <Tag color={t.mau} bordered={false} style={{ fontWeight: 500, marginInlineEnd: 0 }}>{t.chu}</Tag>
}
