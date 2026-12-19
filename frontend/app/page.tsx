'use client';
import Link from 'next/link';
import { AlertTriangle, ClipboardCheck, Headset, Package, UserCheck } from 'lucide-react';
import { Title } from '@/components/ui';
import { useLive, Source } from '@/components/live';
import { OrderStatusChart, type OrderStatusCounts } from '@/components/charts';

type Stats = {
  ordersByStatus: OrderStatusCounts;
  lowStockThreshold: number;
  lowStock: { id: number; name: string; stockQty: number }[];
  openHandoffs: number;
  pendingApprovals?: number;
  pendingAccounts?: number;
};

export default function Home() {
  const { data, live, loading } = useLive<Stats>('stats');
  const kpi = data ? [
    { l: 'Đơn mới', v: data.ordersByStatus.MOI, i: Package, c: 'text-info' },
    { l: 'Đang giao', v: data.ordersByStatus.DANG_GIAO, i: Package, c: 'text-warn' },
    { l: 'Yêu cầu chuyển người đang mở', v: data.openHandoffs, i: Headset, c: 'text-danger' },
    { l: `Sản phẩm tồn ≤ ${data.lowStockThreshold}`, v: data.lowStock.length, i: AlertTriangle, c: 'text-warn' },
  ] : [];
  const hasManager = !!data && data.pendingApprovals !== undefined && data.pendingAccounts !== undefined;
  return (<>
    <Title t="Tổng quan" s="Số liệu tính trực tiếp từ cơ sở dữ liệu." />
    {loading && <div role="status" className="mb-3 text-xs text-muted-fg">Đang tải…</div>}
    {!loading && !live && <div role="alert" className="mb-4 rounded-lg border border-danger/40 bg-danger/10 px-3 py-2 text-sm"><b>Không tải được số liệu tổng quan.</b> Kiểm tra backend đang chạy và bạn đã đăng nhập, rồi tải lại trang.</div>}
    {!loading && live && <Source live={live} loading={loading} />}
    {data && (<>
      {data.openHandoffs > 0 && <Link href="/handoff" className="mb-5 flex items-center gap-3 rounded-xl border border-danger/40 bg-danger/10 p-4"><Headset className="text-danger" /><div><b>{data.openHandoffs} yêu cầu chuyển người đang chờ.</b></div><span className="btn btn-danger ml-auto">Xử lý</span></Link>}
      <div className="mb-5 grid grid-cols-2 gap-3 lg:grid-cols-4">{kpi.map(k => <div key={k.l} className="card p-4"><k.i className={k.c} size={20} /><div className="mt-2 text-3xl font-bold">{k.v}</div><div className="text-sm text-muted-fg">{k.l}</div></div>)}</div>
      {hasManager && (<div className="mb-5 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Link href="/approvals" className="card p-4"><ClipboardCheck className="text-warn" size={20} /><div className="mt-2 text-3xl font-bold">{data.pendingApprovals}</div><div className="text-sm text-muted-fg">Yêu cầu chờ duyệt</div></Link>
        <Link href="/accounts" className="card p-4"><UserCheck className="text-info" size={20} /><div className="mt-2 text-3xl font-bold">{data.pendingAccounts}</div><div className="text-sm text-muted-fg">Tài khoản chờ duyệt</div></Link>
      </div>)}
      <div className="grid gap-4 lg:grid-cols-3">
        <section className="card p-4 lg:col-span-2"><h2 className="mb-2 font-semibold">Số đơn theo trạng thái</h2><OrderStatusChart counts={data.ordersByStatus} /></section>
        <section className="card p-4"><h2 className="mb-3 font-semibold">Tồn kho thấp (≤ {data.lowStockThreshold})</h2>
          {data.lowStock.length === 0 && <p className="text-sm text-muted-fg">Không có sản phẩm nào tồn kho thấp.</p>}
          <ul className="divide-y text-sm">{data.lowStock.map(p => <li key={p.id} className="flex items-center justify-between gap-2 py-2"><span className="font-medium">{p.name}</span><span className={p.stockQty === 0 ? 'font-semibold text-danger' : 'font-semibold text-warn'}>{p.stockQty}</span></li>)}</ul>
          <Link href="/products" className="mt-3 inline-block text-xs text-primary underline">Xem sản phẩm</Link></section>
      </div>
    </>)}
  </>);
}
