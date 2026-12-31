import { createContext, useCallback, useContext, useEffect, useState } from 'react'
import { api } from '../services/api'

// Nạp một lần dữ liệu cho mọi trang quản trị và tự làm mới mỗi 5 giây.
const Ctx = createContext(null)

export function DuLieuQuanTriProvider({ children }) {
  const [du_lieu, datDuLieu] = useState({ don_nhap: [], ho_tro: [], tin_nhan: [], san_pham: [], phien: [], cau_hoi_moi: [], cac_loai: [], ten_sp: {}, thong_ke: {} })
  const [dang_tai, datDangTai] = useState(true)
  const [loi, datLoi] = useState('')

  const tai = useCallback(async () => {
    try {
      const [qt, ph, ch, tk] = await Promise.all([api.quanTri(), api.cacPhien(), api.cauHoiMoi(), api.thongKe()])
      datDuLieu({
        don_nhap: qt.don_nhap || [], ho_tro: qt.ho_tro || [], tin_nhan: qt.tin_nhan || [], san_pham: qt.san_pham || [],
        phien: ph.phien || [], cau_hoi_moi: ch.cau_hoi_moi || [], cac_loai: ch.cac_loai || [], ten_sp: ch.san_pham || {}, thong_ke: tk || {},
      })
      datLoi('')
    } catch (e) {
      datLoi(e.message)
    } finally {
      datDangTai(false)
    }
  }, [])

  useEffect(() => {
    tai()
    const t = setInterval(tai, 5000)
    return () => clearInterval(t)
  }, [tai])

  return <Ctx.Provider value={{ ...du_lieu, dang_tai, loi, tai }}>{children}</Ctx.Provider>
}

export const useDuLieu = () => useContext(Ctx)
