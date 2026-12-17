import './globals.css';
import type { Metadata, Viewport } from 'next';
import { Shell } from '@/components/shell';
import { SwRegister } from '@/components/sw-register';
export const metadata: Metadata = { title: 'Phân Bón AI Agent', description: 'Chăm sóc khách hàng qua Messenger, có giới hạn và duyệt người', manifest: '/manifest.webmanifest', icons: { icon: '/icon.svg' } };
export const viewport: Viewport = { themeColor: '#16a34a', width: 'device-width', initialScale: 1 };
export default function Root({ children }: { children: React.ReactNode }) {
  return (<html lang="vi" suppressHydrationWarning><body><SwRegister /><Shell>{children}</Shell></body></html>);
}
