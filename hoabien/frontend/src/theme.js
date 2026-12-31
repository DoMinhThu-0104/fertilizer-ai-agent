// Hệ thống thiết kế dùng chung cho trang quản trị, trang chat và trang MCP.
export const MAU = {
  chinh: '#15803D',
  chinhHover: '#166534',
  nen: '#F9FAFB',
  the: '#FFFFFF',
  vien: '#E5E7EB',
  chu: '#111827',
  phu: '#6B7280',
  nhat: '#F0FDF4',
}

export const theme = {
  token: {
    colorPrimary: MAU.chinh,
    colorPrimaryHover: MAU.chinhHover,
    colorLink: MAU.chinh,
    colorLinkHover: MAU.chinhHover,
    colorBgLayout: MAU.nen,
    colorBorder: MAU.vien,
    colorBorderSecondary: MAU.vien,
    colorText: MAU.chu,
    colorTextSecondary: MAU.phu,
    borderRadius: 6,
    borderRadiusLG: 8,
    fontFamily: "'Inter', system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif",
    fontSize: 14,
    boxShadow: 'none',
    boxShadowSecondary: '0 4px 12px rgba(17, 24, 39, 0.08)',
  },
  components: {
    Layout: { siderBg: MAU.the, headerBg: MAU.the, bodyBg: MAU.nen },
    Menu: { itemSelectedBg: MAU.nhat, itemSelectedColor: MAU.chinh, itemHoverBg: '#F3F4F6', itemBorderRadius: 6, itemHeight: 40 },
    Card: { headerFontSize: 15 },
    Table: { headerBg: '#F9FAFB', headerColor: '#374151', rowHoverBg: '#F9FAFB', borderColor: MAU.vien },
    Button: { primaryShadow: 'none', defaultShadow: 'none', dangerShadow: 'none', fontWeight: 500 },
  },
}
