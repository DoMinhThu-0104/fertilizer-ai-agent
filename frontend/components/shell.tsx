'use client';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useEffect, useState } from 'react';
import { LayoutDashboard, Inbox, ShieldCheck, Users, BookOpen, Megaphone, ScrollText, SlidersHorizontal, Smartphone, Moon, Sun, Sprout } from 'lucide-react';
import clsx from 'clsx';
import { MockBanner } from '@/components/ui';
const nav = [
  { href: '/', label: 'Tổng quan', icon: LayoutDashboard },
  { href: '/handoff', label: 'Chuyển người', icon: Inbox, badge: 3 },
  { href: '/approvals', label: 'Chờ duyệt', icon: ShieldCheck, badge: 3 },
  { href: '/customers', label: 'Khách hàng', icon: Users },
  { href: '/knowledge', label: 'Tri thức', icon: BookOpen },
  { href: '/marketing', label: 'Marketing', icon: Megaphone },
  { href: '/audit', label: 'Nhật ký', icon: ScrollText },
  { href: '/policy', label: 'Giới hạn bot', icon: SlidersHorizontal },
];
export function Shell({ children }: { children: React.ReactNode }) {
  const path = usePathname();
  const [dark, setDark] = useState(false);
  useEffect(() => { setDark(localStorage.getItem('theme') === 'dark'); }, []);
  useEffect(() => { document.documentElement.classList.toggle('dark', dark); try { localStorage.setItem('theme', dark ? 'dark' : 'light'); } catch {} }, [dark]);
  if (path.startsWith('/portal') || path.startsWith('/chat')) return <>{children}</>;
  const active = (h: string) => (h === '/' ? path === '/' : path.startsWith(h));
  return (
    <div className="min-h-dvh lg:flex">
      <aside className="hidden lg:flex w-60 shrink-0 flex-col gap-1 border-r bg-card p-3 sticky top-0 h-dvh">
        <div className="flex items-center gap-2 px-2 py-3 font-bold"><span className="grid size-8 place-items-center rounded-lg bg-primary text-primary-fg"><Sprout size={18} /></span>Phân Bón AI</div>
        {nav.map(n => (
          <Link key={n.href} href={n.href} className={clsx('flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium', active(n.href) ? 'bg-primary text-primary-fg' : 'text-muted-fg hover:bg-muted')}>
            <n.icon size={18} />{n.label}{n.badge && <span className="ml-auto rounded-full bg-danger px-1.5 text-[11px] text-white">{n.badge}</span>}
          </Link>))}
        <div className="mt-auto flex flex-col gap-1">
          <Link href="/chat" className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-muted"><Smartphone size={18} />Chat thử với bot</Link>
          <Link href="/portal" className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-muted"><Smartphone size={18} />Xem cổng khách</Link>
          <button onClick={() => setDark(!dark)} className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-muted">{dark ? <Sun size={18} /> : <Moon size={18} />}{dark ? 'Giao diện sáng' : 'Giao diện tối'}</button>
        </div>
      </aside>
      <main className="min-w-0 flex-1 p-4 pb-24 lg:p-8"><MockBanner />{children}</main>
      <nav className="fixed inset-x-0 bottom-0 z-20 grid grid-cols-5 border-t bg-card lg:hidden">
        {[nav[0], nav[1], nav[2], nav[3], nav[7]].map(n => (
          <Link key={n.href} href={n.href} className={clsx('relative flex min-h-14 flex-col items-center justify-center gap-0.5 text-[11px]', active(n.href) ? 'text-primary font-semibold' : 'text-muted-fg')}>
            <n.icon size={20} />{n.label}{n.badge && <span className="absolute right-4 top-1.5 size-2 rounded-full bg-danger" />}
          </Link>))}
      </nav>
    </div>);
}
