'use client';

import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import { useEffect, useMemo, useRef, useState } from 'react';
import {
  LayoutDashboard, Inbox, ShieldCheck, Users, BookOpen, Megaphone, ScrollText,
  SlidersHorizontal, Smartphone, Moon, Sun, Sprout, UserCheck, LogOut, Package,
  ClipboardList, Bell, Menu, Search, X, AlertTriangle, MessagesSquare,
} from 'lucide-react';
import clsx from 'clsx';
import { MockBanner } from '@/components/ui';

type BadgeKey = 'handoff' | 'approvals';
type NavGroup = 'Vận hành' | 'Danh mục & Tư vấn' | 'Hệ thống';
type NavItem = { href: string; label: string; group: NavGroup; icon: typeof LayoutDashboard; badge?: BadgeKey; mgr?: boolean };
type Stats = {
  openHandoffs?: unknown;
  pendingApprovals?: unknown;
  pendingAccounts?: unknown;
  lowStock?: unknown[];
};

const positive = (v: unknown): number => (typeof v === 'number' && Number.isFinite(v) && v > 0 ? v : 0);

const nav: NavItem[] = [
  { href: '/', label: 'Tổng quan', group: 'Vận hành', icon: LayoutDashboard },
  { href: '/inbox', label: 'Hội thoại', group: 'Vận hành', icon: MessagesSquare },
  { href: '/handoff', label: 'Chuyển người', group: 'Vận hành', icon: Inbox, badge: 'handoff' },
  { href: '/approvals', label: 'Chờ duyệt', group: 'Vận hành', icon: ShieldCheck, badge: 'approvals', mgr: true },
  { href: '/orders', label: 'Đơn hàng', group: 'Vận hành', icon: ClipboardList },
  { href: '/products', label: 'Sản phẩm', group: 'Danh mục & Tư vấn', icon: Package },
  { href: '/customers', label: 'Khách hàng', group: 'Danh mục & Tư vấn', icon: Users },
  { href: '/knowledge', label: 'Tri thức', group: 'Danh mục & Tư vấn', icon: BookOpen },
  { href: '/marketing', label: 'Marketing', group: 'Danh mục & Tư vấn', icon: Megaphone },
  { href: '/audit', label: 'Nhật ký', group: 'Hệ thống', icon: ScrollText, mgr: true },
  { href: '/accounts', label: 'Tài khoản', group: 'Hệ thống', icon: UserCheck, mgr: true },
  { href: '/policy', label: 'Giới hạn bot', group: 'Hệ thống', icon: SlidersHorizontal },
];

const GROUPS: NavGroup[] = ['Vận hành', 'Danh mục & Tư vấn', 'Hệ thống'];
const isActive = (h: string, p: string) => (h === '/' ? p === '/' : p.startsWith(h));

export function Shell({ children }: { children: React.ReactNode }) {
  const path = usePathname();
  const router = useRouter();
  const [user, setUser] = useState<{ username: string; roles: string[] } | null | undefined>(undefined);
  const [dark, setDark] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [bellOpen, setBellOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [searchOpen, setSearchOpen] = useState(false);
  const [stats, setStats] = useState<{ handoff: number; approvals: number; accounts: number; lowStock: number }>({
    handoff: 0, approvals: 0, accounts: 0, lowStock: 0,
  });

  const searchRef = useRef<HTMLDivElement>(null);
  const bellRef = useRef<HTMLDivElement>(null);

  useEffect(() => { setDark(localStorage.getItem('theme') === 'dark'); }, []);
  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark);
    try { localStorage.setItem('theme', dark ? 'dark' : 'light'); } catch {}
  }, [dark]);

  useEffect(() => {
    function onDocClick(e: MouseEvent) {
      if (searchRef.current && !searchRef.current.contains(e.target as Node)) setSearchOpen(false);
      if (bellRef.current && !bellRef.current.contains(e.target as Node)) setBellOpen(false);
    }
    document.addEventListener('mousedown', onDocClick);
    return () => document.removeEventListener('mousedown', onDocClick);
  }, []);

  useEffect(() => { setDrawerOpen(false); setBellOpen(false); }, [path]);

  const open = path.startsWith('/login') || path.startsWith('/portal') || path.startsWith('/gioi-thieu');

  useEffect(() => {
    if (open) return;
    let off = false;
    fetch('/api/auth/me', { cache: 'no-store' })
      .then(r => (r.ok ? r.json() : null))
      .catch(() => null)
      .then(u => {
        if (off) return;
        setUser(u);
        if (!u) router.replace('/login');
      });
    return () => { off = true; };
  }, [path, open, router]);

  useEffect(() => {
    if (open || !user) return;
    let off = false;
    fetch('/api/backend/stats', { cache: 'no-store' })
      .then(r => (r.ok ? (r.json() as Promise<Stats>) : null))
      .catch(() => null)
      .then(s => {
        if (off) return;
        setStats({
          handoff: positive(s?.openHandoffs),
          approvals: positive(s?.pendingApprovals),
          accounts: positive(s?.pendingAccounts),
          lowStock: Array.isArray(s?.lowStock) ? s.lowStock.length : 0,
        });
      });
    return () => { off = true; };
  }, [path, open, user]);

  async function logout() {
    await fetch('/api/auth/logout', { method: 'POST' });
    setUser(null);
    router.replace('/login');
  }

  const manager = !!user && user.roles.some(r => r === 'ROLE_MANAGER' || r === 'MANAGER');
  const items = useMemo(() => nav.filter(n => !n.mgr || manager), [manager]);
  const searchResults = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return items.slice(0, 6);
    return items.filter(n => n.label.toLowerCase().includes(q) || n.group.toLowerCase().includes(q));
  }, [items, query]);

  if (open) return <>{children}</>;
  if (!user) {
    return (
      <div className="grid min-h-dvh place-items-center bg-bg p-6">
        <div className="flex flex-col items-center gap-3 text-sm text-muted-fg">
          <span className="grid size-10 animate-pulse place-items-center rounded-xl bg-primary text-primary-fg">
            <Sprout size={20} />
          </span>
          Đang kiểm tra đăng nhập…
        </div>
      </div>
    );
  }
  if (path.startsWith('/chat')) return <>{children}</>;

  const blocked = nav.some(n => n.mgr && isActive(n.href, path)) && !manager;
  const counts: Record<BadgeKey, number> = { handoff: stats.handoff, approvals: stats.approvals };
  const totalAlerts = stats.handoff + (manager ? stats.approvals + stats.accounts : 0) + stats.lowStock;
  const mobile = items.filter(n => ['/', '/inbox', '/handoff', '/orders', '/products'].includes(n.href));
  const currentLabel = nav.find(n => isActive(n.href, path))?.label ?? 'Phân Bón AI';

  const renderSidebarContent = () => (
    <>
      <div className="flex items-center gap-2.5 px-2.5 py-3 font-bold">
        <span className="grid size-8 place-items-center rounded-xl bg-primary text-primary-fg shadow-sm">
          <Sprout size={18} />
        </span>
        <div className="leading-tight">
          <div className="text-sm font-bold">Phân Bón AI</div>
          <div className="text-[11px] font-normal text-muted-fg">Vận hành &amp; CSKH</div>
        </div>
      </div>

      <div className="mt-1 flex-1 space-y-4 overflow-y-auto px-0.5">
        {GROUPS.map(group => {
          const groupItems = items.filter(n => n.group === group);
          if (groupItems.length === 0) return null;
          return (
            <div key={group} className="space-y-0.5">
              <div className="px-3 pb-1 text-[10px] font-semibold uppercase tracking-wider text-muted-fg">{group}</div>
              {groupItems.map(n => (
                <Link
                  key={n.href}
                  href={n.href}
                  className={clsx(
                    'flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
                    isActive(n.href, path)
                      ? 'bg-primary text-primary-fg shadow-sm'
                      : 'text-muted-fg hover:bg-surface-elevated hover:text-fg',
                  )}
                >
                  <n.icon size={17} />
                  <span>{n.label}</span>
                  {n.badge && counts[n.badge] > 0 && (
                    <span className={clsx(
                      'ml-auto rounded-full px-1.5 py-0.5 text-[10px] font-bold leading-none',
                      isActive(n.href, path) ? 'bg-white/25 text-white' : 'bg-danger text-white',
                    )}>
                      {counts[n.badge]}
                    </span>
                  )}
                </Link>
              ))}
            </div>
          );
        })}
      </div>

      <div className="mt-3 space-y-0.5 border-t pt-3">
        <Link href="/chat" className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-surface-elevated hover:text-fg">
          <Smartphone size={17} />Chat thử với bot
        </Link>
        <Link href="/portal" className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-surface-elevated hover:text-fg">
          <Smartphone size={17} />Xem cổng khách
        </Link>
        <button onClick={logout} className="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm text-muted-fg hover:bg-danger/10 hover:text-danger">
          <LogOut size={17} />Đăng xuất
        </button>
      </div>
    </>
  );

  return (
    <div className="min-h-dvh lg:flex">
      {/* Desktop Sidebar */}
      <aside className="sticky top-0 hidden h-dvh w-64 shrink-0 flex-col border-r bg-card p-3 lg:flex">
        {renderSidebarContent()}
      </aside>

      {/* Mobile Drawer */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div className="fixed inset-0 bg-black/45 backdrop-blur-[1px]" onClick={() => setDrawerOpen(false)} />
          <aside className="relative z-10 flex h-full w-72 max-w-[82vw] flex-col border-r bg-card p-3 shadow-2xl">
            <button
              aria-label="Đóng menu"
              onClick={() => setDrawerOpen(false)}
              className="absolute right-3 top-3 grid size-8 place-items-center rounded-lg text-muted-fg hover:bg-surface-elevated"
            >
              <X size={18} />
            </button>
            {renderSidebarContent()}
          </aside>
        </div>
      )}

      {/* Main area */}
      <div className="flex min-w-0 flex-1 flex-col">
        {/* Sticky Glass Top Header */}
        <header className="glass-header sticky top-0 z-30 flex h-14 items-center gap-2 border-b px-3 lg:h-16 lg:px-8">
          <button
            aria-label="Mở menu"
            onClick={() => setDrawerOpen(true)}
            className="grid size-9 place-items-center rounded-lg border bg-card text-muted-fg hover:bg-surface-elevated lg:hidden"
          >
            <Menu size={18} />
          </button>

          <div className="truncate text-sm font-semibold lg:hidden">{currentLabel}</div>

          {/* Quick Search (desktop) */}
          <div ref={searchRef} className="relative hidden max-w-sm flex-1 md:block">
            <Search size={15} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted-fg" />
            <input
              value={query}
              onFocus={() => setSearchOpen(true)}
              onChange={e => { setQuery(e.target.value); setSearchOpen(true); }}
              placeholder="Chuyển nhanh đến trang…"
              className="h-9 w-full rounded-lg border bg-card pl-9 pr-3 text-sm outline-none focus:border-primary"
            />
            {searchOpen && (
              <div className="card absolute inset-x-0 top-11 z-40 overflow-hidden p-1 shadow-lg">
                {searchResults.length === 0 ? (
                  <div className="px-3 py-2 text-xs text-muted-fg">Không tìm thấy trang phù hợp.</div>
                ) : searchResults.map(r => (
                  <button
                    key={r.href}
                    type="button"
                    onClick={() => { router.push(r.href); setQuery(''); setSearchOpen(false); }}
                    className="flex w-full items-center gap-2.5 rounded-md px-3 py-2 text-left text-sm hover:bg-surface-elevated"
                  >
                    <r.icon size={15} className="text-muted-fg" />
                    <span>{r.label}</span>
                    <span className="ml-auto text-[11px] text-muted-fg">{r.group}</span>
                  </button>
                ))}
              </div>
            )}
          </div>

          <div className="ml-auto flex items-center gap-1.5">
            {/* Notification Bell */}
            <div ref={bellRef} className="relative">
              <button
                aria-label="Thông báo công việc chờ"
                onClick={() => setBellOpen(v => !v)}
                className="relative grid size-9 place-items-center rounded-lg border bg-card text-muted-fg hover:bg-surface-elevated"
              >
                <Bell size={17} />
                {totalAlerts > 0 && (
                  <span className="absolute -right-1 -top-1 grid min-w-4 place-items-center rounded-full bg-danger px-1 text-[10px] font-bold text-white">
                    {totalAlerts > 99 ? '99+' : totalAlerts}
                  </span>
                )}
              </button>
              {bellOpen && (
                <div className="card absolute right-0 top-11 z-40 w-72 p-2 shadow-xl">
                  <div className="px-2 py-1.5 text-xs font-semibold text-muted-fg">Việc cần xử lý</div>
                  <div className="space-y-0.5 text-sm">
                    <Link href="/handoff" className="flex items-center gap-2 rounded-lg px-2 py-2 hover:bg-surface-elevated">
                      <Inbox size={15} className="text-danger" />
                      <span>Chuyển người đang mở</span>
                      <span className="ml-auto font-bold">{stats.handoff}</span>
                    </Link>
                    {manager && (
                      <>
                        <Link href="/approvals" className="flex items-center gap-2 rounded-lg px-2 py-2 hover:bg-surface-elevated">
                          <ShieldCheck size={15} className="text-warn" />
                          <span>Yêu cầu chờ duyệt</span>
                          <span className="ml-auto font-bold">{stats.approvals}</span>
                        </Link>
                        <Link href="/accounts" className="flex items-center gap-2 rounded-lg px-2 py-2 hover:bg-surface-elevated">
                          <UserCheck size={15} className="text-info" />
                          <span>Tài khoản chờ duyệt</span>
                          <span className="ml-auto font-bold">{stats.accounts}</span>
                        </Link>
                      </>
                    )}
                    <Link href="/products" className="flex items-center gap-2 rounded-lg px-2 py-2 hover:bg-surface-elevated">
                      <AlertTriangle size={15} className="text-warn" />
                      <span>Sản phẩm tồn kho thấp</span>
                      <span className="ml-auto font-bold">{stats.lowStock}</span>
                    </Link>
                  </div>
                </div>
              )}
            </div>

            <button
              aria-label={dark ? 'Chuyển giao diện sáng' : 'Chuyển giao diện tối'}
              onClick={() => setDark(!dark)}
              className="grid size-9 place-items-center rounded-lg border bg-card text-muted-fg hover:bg-surface-elevated"
            >
              {dark ? <Sun size={17} /> : <Moon size={17} />}
            </button>

            <div className="hidden items-center gap-2 rounded-lg border bg-card px-2.5 py-1.5 sm:flex">
              <span className="grid size-6 place-items-center rounded-full bg-primary/15 text-[11px] font-bold text-primary">
                {user.username.slice(0, 1).toUpperCase()}
              </span>
              <div className="leading-tight">
                <div className="text-xs font-semibold">{user.username}</div>
                <div className="text-[10px] text-muted-fg">{manager ? 'Quản lý' : 'Nhân viên'}</div>
              </div>
            </div>
          </div>
        </header>

        <main className="min-w-0 flex-1 p-4 pb-24 lg:p-8">
          <MockBanner />
          {blocked ? (
            <p role="alert" className="card border-danger/40 bg-danger/10 p-4 text-sm">
              Bạn không có quyền xem trang này (cần vai Quản lý).
            </p>
          ) : children}
        </main>
      </div>

      {/* Mobile Bottom Nav */}
      <nav className="fixed inset-x-0 bottom-0 z-20 grid border-t bg-card lg:hidden" style={{ gridTemplateColumns: `repeat(${mobile.length}, minmax(0, 1fr))` }}>
        {mobile.map(n => (
          <Link
            key={n.href}
            href={n.href}
            className={clsx(
              'relative flex min-h-14 flex-col items-center justify-center gap-0.5 text-[11px]',
              isActive(n.href, path) ? 'font-semibold text-primary' : 'text-muted-fg',
            )}
          >
            <n.icon size={19} />
            <span className="truncate">{n.label}</span>
            {n.badge && counts[n.badge] > 0 && (
              <span className="absolute right-4 top-1.5 size-2 rounded-full bg-danger" />
            )}
          </Link>
        ))}
      </nav>
    </div>
  );
}
