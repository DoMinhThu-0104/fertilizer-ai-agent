'use client';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import { LayoutDashboard, Inbox, ShieldCheck, Users, BookOpen, Megaphone, ScrollText, SlidersHorizontal, Smartphone, Moon, Sun, Sprout, UserCheck, LogOut, Package, ClipboardList } from 'lucide-react';
import clsx from 'clsx';
import { MockBanner } from '@/components/ui';
type BadgeKey = 'handoff' | 'approvals';
type NavItem = { href: string; label: string; icon: typeof LayoutDashboard; badge?: BadgeKey; mgr?: boolean };
type Stats = { openHandoffs?: unknown; pendingApprovals?: unknown };
const positive = (v: unknown): number => (typeof v === 'number' && Number.isFinite(v) && v > 0 ? v : 0);
const nav: NavItem[] = [
  { href: '/', label: 'Tổng quan', icon: LayoutDashboard },
  { href: '/handoff', label: 'Chuyển người', icon: Inbox, badge: 'handoff' },
  { href: '/approvals', label: 'Chờ duyệt', icon: ShieldCheck, badge: 'approvals', mgr: true },
  { href: '/products', label: 'Sản phẩm', icon: Package },
  { href: '/customers', label: 'Khách hàng', icon: Users },
  { href: '/orders', label: 'Đơn hàng', icon: ClipboardList },
  { href: '/knowledge', label: 'Tri thức', icon: BookOpen },
  { href: '/marketing', label: 'Marketing', icon: Megaphone },
  { href: '/audit', label: 'Nhật ký', icon: ScrollText, mgr: true },
  { href: '/accounts', label: 'Tài khoản', icon: UserCheck, mgr: true },
  { href: '/policy', label: 'Giới hạn bot', icon: SlidersHorizontal },
];
const active0 = (h: string, p: string) => (h === '/' ? p === '/' : p.startsWith(h));
export function Shell({ children }: { children: React.ReactNode }) {
  const path = usePathname();
  const router = useRouter();
  const [user, setUser] = useState<{ username: string; roles: string[] } | null | undefined>(undefined);
  const [dark, setDark] = useState(false);
  const [counts, setCounts] = useState<Record<BadgeKey, number>>({ handoff: 0, approvals: 0 });
  useEffect(() => { setDark(localStorage.getItem('theme') === 'dark'); }, []);
  useEffect(() => { document.documentElement.classList.toggle('dark', dark); try { localStorage.setItem('theme', dark ? 'dark' : 'light'); } catch {} }, [dark]);
  const open = path.startsWith('/login') || path.startsWith('/portal');
  useEffect(() => {
    if (open) return;
    let off = false;
    fetch('/api/auth/me', { cache: 'no-store' }).then(r => (r.ok ? r.json() : null)).catch(() => null).then(u => {
      if (off) return;
      setUser(u);
      if (!u) router.replace('/login');
    });
    return () => { off = true; };
  }, [path, open, router]);
  // Số đỏ ở thanh bên lấy từ /api/backend/stats; 0, thiếu hoặc lỗi thì không hiện.
  useEffect(() => {
    if (open || !user) return;
    let off = false;
    fetch('/api/backend/stats', { cache: 'no-store' })
      .then(r => (r.ok ? (r.json() as Promise<Stats>) : null))
      .catch(() => null)
      .then(s => { if (!off) setCounts({ handoff: positive(s?.openHandoffs), approvals: positive(s?.pendingApprovals) }); });
    return () => { off = true; };
  }, [path, open, user]);
  async function logout() { await fetch('/api/auth/logout', { method: 'POST' }); setUser(null); router.replace('/login'); }
  if (open) return <>{children}</>;
  if (!user) return <div className="grid min-h-dvh place-items-center text-sm text-muted-fg">Đang kiểm tra đăng nhập…</div>;
  const manager = user.roles.some(r => r === 'ROLE_MANAGER' || r === 'MANAGER');
  const items = nav.filter(n => !n.mgr || manager);
  const blocked = nav.some(n => n.mgr && active0(n.href, path)) && !manager;
  if (path.startsWith('/chat')) return <>{children}</>;
  const mobile = items.filter(n => ['/', '/handoff', '/approvals', '/customers', '/policy'].includes(n.href));
  const active = (h: string) => (h === '/' ? path === '/' : path.startsWith(h));
  return (
    <div className="min-h-dvh lg:flex">
      <aside className="hidden lg:flex w-60 shrink-0 flex-col gap-1 border-r bg-card p-3 sticky top-0 h-dvh">
        <div className="flex items-center gap-2 px-2 py-3 font-bold"><span className="grid size-8 place-items-center rounded-lg bg-primary text-primary-fg"><Sprout size={18} /></span>Phân Bón AI</div>
        {items.map(n => (
          <Link key={n.href} href={n.href} className={clsx('flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium', active(n.href) ? 'bg-primary text-primary-fg' : 'text-muted-fg hover:bg-muted')}>
            <n.icon size={18} />{n.label}{n.badge && counts[n.badge] > 0 && <span className="ml-auto rounded-full bg-danger px-1.5 text-[11px] text-white">{counts[n.badge]}</span>}
          </Link>))}
        <div className="mt-auto flex flex-col gap-1">
          <div className="px-3 py-1 text-xs text-muted-fg">{user.username} · {manager ? 'Quản lý' : 'Nhân viên'}</div>
          <button onClick={logout} className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-muted"><LogOut size={18} />Đăng xuất</button>
          <Link href="/chat" className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-muted"><Smartphone size={18} />Chat thử với bot</Link>
          <Link href="/portal" className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-muted"><Smartphone size={18} />Xem cổng khách</Link>
          <button onClick={() => setDark(!dark)} className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-muted">{dark ? <Sun size={18} /> : <Moon size={18} />}{dark ? 'Giao diện sáng' : 'Giao diện tối'}</button>
        </div>
      </aside>
      <main className="min-w-0 flex-1 p-4 pb-24 lg:p-8"><MockBanner />{blocked ? <p role="alert" className="card p-4 text-sm">Bạn không có quyền xem trang này (cần vai Quản lý).</p> : children}</main>
      <nav className="fixed inset-x-0 bottom-0 z-20 grid border-t bg-card lg:hidden" style={{ gridTemplateColumns: `repeat(${mobile.length + 1}, minmax(0, 1fr))` }}>
        {mobile.map(n => (
          <Link key={n.href} href={n.href} className={clsx('relative flex min-h-14 flex-col items-center justify-center gap-0.5 text-[11px]', active(n.href) ? 'text-primary font-semibold' : 'text-muted-fg')}>
            <n.icon size={20} />{n.label}{n.badge && counts[n.badge] > 0 && <span className="absolute right-4 top-1.5 size-2 rounded-full bg-danger" />}
          </Link>))}
        <button onClick={logout} className="flex min-h-14 flex-col items-center justify-center gap-0.5 text-[11px] text-muted-fg"><LogOut size={20} />Thoát</button>
      </nav>
    </div>);
}
