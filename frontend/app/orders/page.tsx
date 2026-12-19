'use client';
import { useState } from 'react';
import { Title, Badge } from '@/components/ui';
import { useLive, Source } from '@/components/live';
import { post, inputCls } from '@/components/me';
import { vnd } from '@/lib/mock';

type O = { id: number; customerId: number; customerName: string; status: string; totalVnd: number; createdAt?: string };
type P = { id: number; name: string; unit: string; priceVnd: number; stockQty: number };
type C = { id: number; displayName: string };
type L = { productId: number; productName: string; qty: number; unitPriceVnd: number };
const label: Record<string, string> = { MOI: 'Mới', DANG_GIAO: 'Đang giao', DA_GIAO: 'Đã giao', HUY: 'Đã hủy' };
const tone: Record<string, 'blue' | 'amber' | 'green' | 'red'> = { MOI: 'blue', DANG_GIAO: 'amber', DA_GIAO: 'green', HUY: 'red' };
const next: Record<string, string[]> = { MOI: ['DANG_GIAO', 'HUY'], DANG_GIAO: ['DA_GIAO', 'HUY'], DA_GIAO: [], HUY: [] };

export default function Page() {
  const orders = useLive<O[]>('orders');
  const products = useLive<P[]>('products');
  const customers = useLive<C[]>('customers');
  const [cid, setCid] = useState('');
  const [rows, setRows] = useState<{ productId: string; qty: string }[]>([{ productId: '', qty: '1' }]);
  const [msg, setMsg] = useState('');
  const [open, setOpen] = useState<{ id: number; lines: L[] } | null>(null);

  async function create(e: React.FormEvent) {
    e.preventDefault(); setMsg('');
    const items = rows.filter(r => r.productId).map(r => ({ productId: Number(r.productId), qty: Number(r.qty) }));
    if (!cid || items.length === 0) { setMsg('Chọn khách và ít nhất một sản phẩm.'); return; }
    const r = await post('orders', { customerId: Number(cid), items });
    if (!r.ok) { setMsg(r.status === 409 ? 'Không đủ tồn kho cho một sản phẩm.' : `Không tạo được đơn (mã ${r.status}).`); return; }
    setRows([{ productId: '', qty: '1' }]); orders.reload(); products.reload();
  }
  async function change(id: number, status: string) {
    setMsg('');
    const r = await post(`orders/${id}/status`, { status });
    if (!r.ok) { setMsg(`Không đổi được trạng thái (mã ${r.status}).`); return; }
    orders.reload(); products.reload();
  }
  async function toggle(id: number) {
    if (open?.id === id) { setOpen(null); return; }
    const r = await fetch(`/api/backend/orders/${id}/lines`, { cache: 'no-store' });
    setOpen({ id, lines: r.ok ? await r.json() : [] });
  }
  const set = (i: number, patch: Partial<{ productId: string; qty: string }>) => setRows(rows.map((r, j) => (j === i ? { ...r, ...patch } : r)));

  return (<>
    <Title t="Đơn hàng" s="Đặt đơn trừ tồn kho ngay; hủy đơn hoàn lại tồn kho. Đơn đã giao hoặc đã hủy không đổi trạng thái nữa." />
    <Source live={orders.live} loading={orders.loading} />
    {msg && <p role="alert" className="mb-3 text-sm text-danger">{msg}</p>}
    <form onSubmit={create} className="card mb-4 space-y-3 p-4">
      <label className="block text-sm">Khách hàng
        <select className={inputCls} value={cid} onChange={e => setCid(e.target.value)} required>
          <option value="">— chọn khách —</option>{(customers.data ?? []).map(c => <option key={c.id} value={c.id}>{c.displayName}</option>)}</select></label>
      {rows.map((r, i) => (
        <div key={i} className="flex flex-wrap items-end gap-3">
          <label className="min-w-60 flex-1 text-sm">Sản phẩm
            <select className={inputCls} value={r.productId} onChange={e => set(i, { productId: e.target.value })}>
              <option value="">— chọn sản phẩm —</option>{(products.data ?? []).map(p => <option key={p.id} value={p.id}>{p.name} (còn {p.stockQty}, {vnd(p.priceVnd)})</option>)}</select></label>
          <label className="w-28 text-sm">Số lượng<input className={inputCls} type="number" min={1} max={10000} value={r.qty} onChange={e => set(i, { qty: e.target.value })} /></label>
          {rows.length > 1 && <button type="button" onClick={() => setRows(rows.filter((_, j) => j !== i))} className="rounded-lg border px-3 py-2 text-sm">Bỏ dòng</button>}
        </div>))}
      <div className="flex gap-2">
        <button type="button" onClick={() => setRows([...rows, { productId: '', qty: '1' }])} className="rounded-lg border px-3 py-2 text-sm">Thêm dòng</button>
        <button className="rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-fg">Tạo đơn</button>
      </div>
    </form>
    {orders.live && orders.data && (
      <div className="card divide-y">{orders.data.length === 0 && <p className="p-3 text-sm">Chưa có đơn.</p>}
        {orders.data.map(o => (
          <div key={o.id} className="p-3 text-sm">
            <div className="flex flex-wrap items-center gap-3">
              <span className="font-mono">#{o.id}</span><span className="min-w-40 flex-1 font-medium">{o.customerName}</span>
              <span className="whitespace-nowrap">{vnd(o.totalVnd)}</span><Badge c={tone[o.status] ?? 'gray'}>{label[o.status] ?? o.status}</Badge>
              <button onClick={() => toggle(o.id)} className="rounded-lg border px-3 py-1">{open?.id === o.id ? 'Ẩn' : 'Chi tiết'}</button>
              {(next[o.status] ?? []).map(s => <button key={s} onClick={() => change(o.id, s)} className={`rounded-lg px-3 py-1 ${s === 'HUY' ? 'border text-danger' : 'bg-primary text-primary-fg'}`}>{s === 'HUY' ? 'Hủy đơn' : label[s]}</button>)}
            </div>
            {open?.id === o.id && <ul className="mt-2 list-disc pl-6 text-muted-fg">{open.lines.map(l => <li key={l.productId}>{l.productName} × {l.qty} · {vnd(l.unitPriceVnd)}</li>)}</ul>}
          </div>))}
      </div>)}
  </>);
}
