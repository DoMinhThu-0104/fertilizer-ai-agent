import { Layout, Menu, Badge, Typography, Alert } from 'antd'
import { AppstoreOutlined, MessageOutlined, CustomerServiceOutlined, FileTextOutlined, CheckSquareOutlined,
  TagsOutlined, CommentOutlined, ApiOutlined } from '@ant-design/icons'
import { Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useDuLieu } from '../hooks/DuLieuQuanTri'

const { Sider, Content } = Layout

export default function BoCucQuanTri() {
  const di = useNavigate()
  const { pathname } = useLocation()
  const { ho_tro, cau_hoi_moi, loi } = useDuLieu()
  const chua_xu_ly = ho_tro.filter((r) => r.trang_thai === 'chưa xử lý').length
  const cho_duyet = cau_hoi_moi.filter((r) => r.trang_thai === 'chờ duyệt').length

  const nhom_chinh = [
    { key: '/admin', icon: <AppstoreOutlined />, label: 'Tổng quan' },
    { key: '/admin/cuoc-tro-chuyen', icon: <MessageOutlined />, label: 'Cuộc trò chuyện' },
    { key: '/admin/can-nhan-vien', icon: <CustomerServiceOutlined />, label: <span style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>Cần nhân viên xử lý <Badge count={chua_xu_ly} size="small" color="#D97706" /></span> },
    { key: '/admin/don-nhap', icon: <FileTextOutlined />, label: 'Đơn nháp' },
    { key: '/admin/cau-hoi-cho-duyet', icon: <CheckSquareOutlined />, label: <span style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>Câu hỏi chờ duyệt <Badge count={cho_duyet} size="small" color="#6B7280" /></span> },
    { key: '/admin/bang-gia', icon: <TagsOutlined />, label: 'Bảng giá' },
  ]
  const lien_ket = [
    { key: '/', icon: <CommentOutlined />, label: 'Trang chat' },
    { key: '/admin/mcp', icon: <ApiOutlined />, label: 'Máy chủ MCP' },
  ]
  const chon = (k) => (k === '/' ? window.open('/', '_blank') : di(k))

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider width={240} style={{ position: 'fixed', insetBlock: 0, left: 0, borderRight: '1px solid #E5E7EB', overflow: 'auto' }}>
        <div style={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
          <div style={{ padding: '20px 20px 16px', borderBottom: '1px solid #E5E7EB' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <div style={{ width: 32, height: 32, borderRadius: 6, background: '#15803D', color: '#fff', fontWeight: 700, display: 'grid', placeItems: 'center', fontSize: 14 }}>HB</div>
              <div>
                <div style={{ fontWeight: 700, fontSize: 15, lineHeight: '18px' }}>HoaBien</div>
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>Quản trị tư vấn phân bón</Typography.Text>
              </div>
            </div>
          </div>
          <div style={{ padding: '12px 10px 0' }}>
            <Menu mode="inline" selectedKeys={[pathname === '/admin/' ? '/admin' : pathname]} items={nhom_chinh} onClick={({ key }) => chon(key)} style={{ borderInlineEnd: 'none' }} />
            <div style={{ padding: '14px 14px 6px', fontSize: 11, fontWeight: 600, letterSpacing: 0.6, color: '#9CA3AF', textTransform: 'uppercase' }}>Liên kết</div>
            <Menu mode="inline" selectable={false} selectedKeys={[pathname]} items={lien_ket} onClick={({ key }) => chon(key)} style={{ borderInlineEnd: 'none' }} />
          </div>
          <div style={{ marginTop: 'auto', padding: 14 }}>
            <div style={{ border: '1px solid #E5E7EB', borderRadius: 6, padding: '10px 12px', background: '#F9FAFB', fontSize: 12, lineHeight: 1.5 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontWeight: 600, color: loi ? '#B91C1C' : '#15803D' }}>
                <span style={{ width: 7, height: 7, borderRadius: 4, background: loi ? '#B91C1C' : '#16A34A' }} />
                {loi ? 'Mất kết nối máy chủ' : 'Máy chủ cục bộ đang chạy'}
              </div>
              <div style={{ color: '#6B7280', marginTop: 2 }}>127.0.0.1 · có mật khẩu, chưa có HTTPS. Không đưa lên Internet.</div>
            </div>
          </div>
        </div>
      </Sider>
      <Layout style={{ marginLeft: 240 }}>
        <Content style={{ padding: '28px 32px', maxWidth: 1240 }}>
          {loi && <Alert type="error" showIcon message={loi} style={{ marginBottom: 16 }} />}
          <Outlet />
        </Content>
      </Layout>
    </Layout>
  )
}
