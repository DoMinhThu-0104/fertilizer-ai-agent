import React from 'react'
import ReactDOM from 'react-dom/client'
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom'
import { ConfigProvider, App as AntApp } from 'antd'
import viVN from 'antd/locale/vi_VN'
import '@fontsource/inter/400.css'
import '@fontsource/inter/500.css'
import '@fontsource/inter/600.css'
import '@fontsource/inter/700.css'
import './styles.css'
import { theme } from './theme'
import { DuLieuQuanTriProvider } from './hooks/DuLieuQuanTri'
import BoCucQuanTri from './components/BoCucQuanTri'
import TongQuan from './pages/TongQuan'
import CuocTroChuyenTrang from './pages/CuocTroChuyenTrang'
import CanNhanVienTrang from './pages/CanNhanVienTrang'
import DonNhapTrang from './pages/DonNhapTrang'
import CauHoiChoDuyetTrang from './pages/CauHoiChoDuyetTrang'
import BangGiaTrang from './pages/BangGiaTrang'
import MayChuMcpTrang from './pages/MayChuMcpTrang'
import TrangChat from './pages/TrangChat'

function QuanTri() {
  return <DuLieuQuanTriProvider><BoCucQuanTri /></DuLieuQuanTriProvider>
}

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <ConfigProvider theme={theme} locale={viVN}>
      <AntApp>
        <BrowserRouter>
          <Routes>
            <Route path="/" element={<TrangChat />} />
            <Route path="/mcp" element={<Navigate to="/admin/mcp" replace />} />
            <Route path="/admin" element={<QuanTri />}>
              <Route index element={<TongQuan />} />
              <Route path="cuoc-tro-chuyen" element={<CuocTroChuyenTrang />} />
              <Route path="can-nhan-vien" element={<CanNhanVienTrang />} />
              <Route path="don-nhap" element={<DonNhapTrang />} />
              <Route path="cau-hoi-cho-duyet" element={<CauHoiChoDuyetTrang />} />
              <Route path="bang-gia" element={<BangGiaTrang />} />
              <Route path="mcp" element={<MayChuMcpTrang />} />
            </Route>
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </BrowserRouter>
      </AntApp>
    </ConfigProvider>
  </React.StrictMode>,
)
