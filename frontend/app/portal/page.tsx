'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { Eye, MessageSquare, Package, Search, Wallet } from 'lucide-react';
import { EmptyState, Skeleton, Title } from '@/components/ui';
import { vnd } from '@/lib/mock';

type CustomerRef = { id: number; name: string };
type RecentOrder = { id: number; createdAt: string; items: string | null; totalVnd: number; status: string };
type PriceRow = { name: string; unit: string; priceVnd: number; stockQty: number };
type PortalView = {
  customer: CustomerRef; debtVnd: number; creditLimitVnd: number | null;
  orders: RecentOrder[]; prices: PriceRow[]; conversationId: number | null;
};

const STATUS: Record<string, string> = { MOI: 'Mới', DANG_GIAO: 'Đang giao', DA_GIAO: 'Đã giao', HUY: 'Đã hủy' };

/** Cổng khách ở chế độ nhân viên xem thử: chọn một khách để xem đúng những gì khách đó thấy. Chỉ đọc. */
export default function Portal() {
  const [q, setQ] = useState('');
  const [list, setList] = useState<CustomerRef[] | null>(null);
  const [listError, setListError] = useState(false);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [view, setView] = useState<PortalView | null>(null);
  const [viewState, setViewState] = useState<'idle' | 'loading' | 'error'>('idle');

  useEffect(() => {
    let off = false;
    const t = setTimeout(() => {
      fetch(`/api/backend/portal/customers?q=${encodeURIComponent(q.trim())}`, { cache: 'no-store' })
        .then(r => (r.ok ? (r.json() as Promise<CustomerRef[]>) : Promise.reject(r.status)))
        .then(d => { if (!off) { setList(Array.isArray(d) ? d : []); setListError(false); } })
        .catch(() => { if (!off) { setList([]); setListError(true); } });
    }, 250);
    return () => { off = true; clearTimeout(t); };
  }, [q]);

  useEffect(() => {
    if (selectedId === null) { setView(null); setViewState('idle'); return; }
    let off = false;
    setViewState('loading');
    fetch(`/api/backend/portal/customers/${selectedId}`, { cache: 'no-store' })
      .then(r => (r.ok ? (r.json() as Promise<PortalView>) : Promise.reject(r.status)))
      .then(d => { if (!off) { setView(d); setViewState('idle'); } })
      .catch(() => { if (!off) { setView(null); setViewState('error'); } });
    return () => { off = true; };
  }, [selectedId]);

  const inboxHref = view?.conversationId ? `/inbox?c=${view.conversationId}` : '/inbox';

  return (
    <div className="mx-auto max-w-3xl">
      <Title t="Cổng khách (nhân viên xem thử)" s="Chọn một khách để xem đúng dữ liệu cổng khách của khách đó. Trang chỉ đọc, mỗi lần xem được ghi vào nhật ký." />

      <section className="card mb-4 p-4">
        <label className="mb-2 block text-sm font-semibold" htmlFor="portal-search">Chọn khách</label>
        <div className="flex items-center gap-2 rounded-lg border bg-card px-3">
          <Search size={14} className="text-muted-fg" />
          <input id="portal-search" value={q} onChange={e => setQ(e.target.value)} placeholder="Tìm theo tên khách"
            maxLength={60} className="h-9 flex-1 bg-transparent text-sm outline-none" />
        </div>
        <div className="mt-3 max-h-56 overflow-y-auto">
          {list === null ? <Skeleton className="h-16" />
            : listError ? <p className="text-sm text-danger">Không tải được danh sách khách.</p>
            : list.length === 0 ? <p className="text-sm text-muted-fg">Không có khách nào khớp.</p>
            : <ul className="flex flex-wrap gap-2">
                {list.map(c => (
                  <li key={c.id}>
                    <button onClick={() => setSelectedId(c.id)} aria-pressed={selectedId === c.id}
                      className={`rounded-full border px-3 py-1 text-sm ${selectedId === c.id ? 'border-primary bg-primary/15 font-semibold text-primary' : 'hover:bg-surface-elevated'}`}>
                      {c.name}
                    </button>
                  </li>
                ))}
              </ul>}
        </div>
      </section>

      {view && (
        <div role="status" className="sticky top-16 z-20 mb-4 lg:top-20 flex items-center gap-2 rounded-xl border border-info/40 bg-info/15 px-3.5 py-2.5 text-sm backdrop-blur">
          <Eye size={16} className="shrink-0 text-info" />
          <span>Đang xem thử với tư cách khách: <b>{view.customer.name}</b>. Chế độ xem của nhân viên, chỉ đọc.</span>
        </div>
      )}

      {selectedId === null ? <EmptyState title="Chưa chọn khách" description="Chọn một khách ở trên để xem hạn mức, đơn gần đây, giá và tồn như khách thấy." />
        : viewState === 'loading' ? <Skeleton className="h-64" />
        : viewState === 'error' || !view ? <EmptyState title="Không tải được dữ liệu khách này" description="Thử chọn lại, hoặc kiểm tra backend." />
        : (
          <div className="space-y-4">
            <section className="card p-4">
              <div className="flex items-center gap-2 text-sm text-muted-fg"><Wallet size={16} />Công nợ của khách</div>
              <div className="mt-1 text-3xl font-bold">{vnd(view.debtVnd)}</div>
              <div className="mt-1 text-xs text-muted-fg">
                {view.creditLimitVnd === null
                  ? 'Hạn mức: chưa có dữ liệu hạn mức trong hệ thống.'
                  : `Hạn mức ${vnd(view.creditLimitVnd)}.`}
              </div>
            </section>

            <section className="card p-4">
              <h2 className="mb-2 flex items-center gap-2 font-semibold"><Package size={16} />Đơn gần đây</h2>
              {view.orders.length === 0 ? <p className="text-sm text-muted-fg">Khách chưa có đơn nào.</p>
                : view.orders.map(o => (
                  <div key={o.id} className="flex items-center justify-between border-t py-2 text-sm first:border-0">
                    <div><div className="font-medium">#{o.id} · {new Date(o.createdAt).toLocaleDateString('vi-VN')}</div><div className="text-xs text-muted-fg">{o.items ?? 'Chưa có chi tiết hàng'}</div></div>
                    <div className="text-right"><div>{vnd(o.totalVnd)}</div><div className={`text-xs ${o.status === 'DANG_GIAO' ? 'text-info' : 'text-muted-fg'}`}>{STATUS[o.status] ?? o.status}</div></div>
                  </div>
                ))}
            </section>

            <section className="card p-4">
              <h2 className="mb-2 font-semibold">Giá và tồn hôm nay</h2>
              {view.prices.length === 0 ? <p className="text-sm text-muted-fg">Chưa có sản phẩm.</p>
                : view.prices.map(p => (
                  <div key={p.name} className="flex items-center justify-between border-t py-2 text-sm first:border-0">
                    <span>{p.name}</span>
                    <span className="text-right"><b>{vnd(p.priceVnd)}</b>/{p.unit}<br />
                      <span className={p.stockQty === 0 ? 'text-danger' : p.stockQty < 100 ? 'text-warn' : 'text-primary'}>
                        {p.stockQty === 0 ? 'Hết hàng' : p.stockQty < 100 ? `Sắp hết (${p.stockQty})` : 'Còn hàng'}
                      </span>
                    </span>
                  </div>
                ))}
            </section>

            <Link href={inboxHref} className="btn btn-primary w-full justify-center">
              <MessageSquare size={16} />Mở hội thoại của khách này
            </Link>
            {!view.conversationId && <p className="text-center text-xs text-muted-fg">Khách chưa liên kết Messenger nên chưa có hội thoại riêng; nút mở hộp thư chung.</p>}
          </div>
        )}
    </div>
  );
}
