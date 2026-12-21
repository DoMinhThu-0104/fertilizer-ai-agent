'use client';
import { useState } from 'react';
import { Title, Badge } from '@/components/ui';
import { useLive, Source } from '@/components/live';
import { useMe, post, inputCls } from '@/components/me';
import { vnd } from '@/lib/mock';

type C = { id: number; displayName: string; debtVnd: number; linked: boolean; orders: number };

export default function Page() {
  const { data, live, loading, reload } = useLive<C[]>('customers');
  const { manager } = useMe();
  const [name, setName] = useState('');
  const [edit, setEdit] = useState<C | null>(null);
  const [debt, setDebt] = useState('');
  const [msg, setMsg] = useState('');
  const [code, setCode] = useState<{ id: number; text: string } | null>(null);

  async function create(e: React.FormEvent) {
    e.preventDefault(); setMsg('');
    const r = await post('customers', { displayName: name.trim() });
    if (!r.ok) { setMsg(`Không tạo được (mã ${r.status}).`); return; }
    setName(''); reload();
  }
  async function saveEdit(e: React.FormEvent) {
    e.preventDefault(); if (!edit) return; setMsg('');
    const r = await post(`customers/${edit.id}/update`, { displayName: edit.displayName.trim(), debtVnd: debt === '' ? null : Number(debt) });
    if (!r.ok) { setMsg(`Không lưu được (mã ${r.status}).`); return; }
    setEdit(null); reload();
  }
  async function linkCode(id: number) {
    setMsg('');
    const r = await post(`customers/${id}/link-code`);
    if (!r.ok) { setMsg(`Không cấp được mã (mã ${r.status}).`); return; }
    const d = r.data ?? {};
    setCode({ id, text: String(d.code ?? JSON.stringify(d)) });
  }

  return (<>
    <Title t="Khách hàng" s="Dữ liệu thật. Danh tính trên Messenger chỉ được xác nhận bằng mã liên kết một lần do nhân viên cấp, không từ nội dung tin nhắn." />
    <Source live={live} loading={loading} />
    {msg && <p role="alert" className="mb-3 text-sm text-danger">{msg}</p>}
    <form onSubmit={create} className="card mb-4 flex flex-wrap items-end gap-3 p-4">
      <label className="min-w-60 flex-1 text-sm">Tên khách hàng mới<input className={inputCls} value={name} onChange={e => setName(e.target.value)} maxLength={120} required /></label>
      <button className="rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-fg">Thêm khách</button>
    </form>
    {edit && manager && (
      <form onSubmit={saveEdit} className="card mb-4 flex flex-wrap items-end gap-3 p-4">
        <label className="min-w-60 flex-1 text-sm">Tên<input className={inputCls} value={edit.displayName} onChange={e => setEdit({ ...edit, displayName: e.target.value })} maxLength={120} required /></label>
        <label className="w-48 text-sm">Công nợ (VND)<input className={inputCls} type="number" min={0} value={debt} onChange={e => setDebt(e.target.value)} /></label>
        <button className="rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-fg">Lưu</button>
        <button type="button" onClick={() => setEdit(null)} className="rounded-lg border px-4 py-2 text-sm">Hủy</button>
      </form>)}
    {live && data && (
      <div className="card overflow-x-auto"><table className="w-full whitespace-nowrap text-sm"><thead className="bg-muted text-left text-muted-fg"><tr>{['Mã', 'Tên', 'Liên kết', 'Công nợ', 'Đơn', ''].map(h => <th key={h} className="whitespace-nowrap px-3 py-2">{h}</th>)}</tr></thead>
        <tbody>{data.length === 0 && <tr><td className="p-3" colSpan={6}>Chưa có khách hàng.</td></tr>}
          {data.map(c => (<tr key={c.id} className="border-t"><td className="px-3 py-2">{c.id}</td><td className="px-3 py-2 font-medium">{c.displayName}</td>
            <td className="px-3 py-2">{c.linked ? <Badge c="green">Đã liên kết</Badge> : <Badge c="amber">Chưa liên kết</Badge>}</td>
            <td className="px-3 py-2 whitespace-nowrap">{vnd(c.debtVnd)}</td><td className="px-3 py-2">{c.orders}</td>
            <td className="px-3 py-2 text-right whitespace-nowrap">
              {code?.id === c.id && <span className="mr-2 rounded bg-muted px-2 py-1 font-mono text-xs">{code.text}</span>}
              <button onClick={() => linkCode(c.id)} className="mr-2 rounded-lg border px-3 py-1">Cấp mã liên kết</button>
              {manager && <button onClick={() => { setEdit(c); setDebt(String(c.debtVnd)); }} className="rounded-lg border px-3 py-1">Sửa</button>}</td></tr>))}</tbody></table></div>)}
  </>);
}
