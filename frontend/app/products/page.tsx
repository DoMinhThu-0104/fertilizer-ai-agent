'use client';
import { useState } from 'react';
import { Title } from '@/components/ui';
import { useLive, Source } from '@/components/live';
import { useMe, post, inputCls } from '@/components/me';
import { vnd } from '@/lib/mock';

type P = { id: number; name: string; unit: string; priceVnd: number; stockQty: number };
const empty = { name: '', unit: 'bao', priceVnd: '', stockQty: '' };

export default function Page() {
  const { data, live, loading, reload } = useLive<P[]>('products');
  const { manager } = useMe();
  const [f, setF] = useState(empty);
  const [edit, setEdit] = useState<number | null>(null);
  const [msg, setMsg] = useState('');

  async function save(e: React.FormEvent) {
    e.preventDefault(); setMsg('');
    const body = { name: f.name.trim(), unit: f.unit.trim(), priceVnd: Number(f.priceVnd), stockQty: Number(f.stockQty) };
    const r = edit ? await post(`products/${edit}/update`, body) : await post('products', body);
    if (!r.ok) { setMsg(`Không lưu được (mã ${r.status}). Kiểm tra tên, đơn giá và tồn kho.`); return; }
    setF(empty); setEdit(null); reload();
  }
  function startEdit(p: P) { setEdit(p.id); setF({ name: p.name, unit: p.unit, priceVnd: String(p.priceVnd), stockQty: String(p.stockQty) }); }

  return (<>
    <Title t="Sản phẩm và tồn kho" s="Dữ liệu thật trong cơ sở dữ liệu. Bot tra giá và tồn kho từ chính bảng này. Chỉ Quản lý được thêm và sửa." />
    <Source live={live} loading={loading} />
    {manager && (
      <form onSubmit={save} className="card mb-4 grid gap-3 p-4 sm:grid-cols-5">
        <label className="text-sm sm:col-span-2">Tên sản phẩm<input className={inputCls} value={f.name} onChange={e => setF({ ...f, name: e.target.value })} maxLength={120} required /></label>
        <label className="text-sm">Đơn vị<input className={inputCls} value={f.unit} onChange={e => setF({ ...f, unit: e.target.value })} maxLength={20} required /></label>
        <label className="text-sm">Đơn giá (VND)<input className={inputCls} type="number" min={0} value={f.priceVnd} onChange={e => setF({ ...f, priceVnd: e.target.value })} required /></label>
        <label className="text-sm">Tồn kho<input className={inputCls} type="number" min={0} value={f.stockQty} onChange={e => setF({ ...f, stockQty: e.target.value })} required /></label>
        <div className="flex items-center gap-2 sm:col-span-5">
          <button className="rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-fg">{edit ? 'Lưu thay đổi' : 'Thêm sản phẩm'}</button>
          {edit && <button type="button" onClick={() => { setEdit(null); setF(empty); }} className="rounded-lg border px-4 py-2 text-sm">Hủy sửa</button>}
          {msg && <span role="alert" className="text-sm text-danger">{msg}</span>}
        </div>
      </form>)}
    {live && data && (
      <div className="card overflow-x-auto"><table className="w-full whitespace-nowrap text-sm"><thead className="bg-muted text-left text-muted-fg"><tr>{['Tên', 'Đơn vị', 'Đơn giá', 'Tồn kho', ''].map(h => <th key={h} className="whitespace-nowrap px-3 py-2">{h}</th>)}</tr></thead>
        <tbody>{data.length === 0 && <tr><td className="p-3" colSpan={5}>Chưa có sản phẩm.</td></tr>}
          {data.map(p => (<tr key={p.id} className="border-t"><td className="px-3 py-2 font-medium">{p.name}</td><td className="px-3 py-2">{p.unit}</td><td className="px-3 py-2 whitespace-nowrap">{vnd(p.priceVnd)}</td>
            <td className={`px-3 py-2 ${p.stockQty === 0 ? 'text-danger' : ''}`}>{p.stockQty}</td>
            <td className="px-3 py-2 text-right">{manager && <button onClick={() => startEdit(p)} className="rounded-lg border px-3 py-1">Sửa</button>}</td></tr>))}</tbody></table></div>)}
  </>);
}
