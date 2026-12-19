'use client';
import { useState } from 'react';
import { Title } from '@/components/ui';
import { useLive, Source } from '@/components/live';
import { useMe, post, inputCls } from '@/components/me';

type K = { id: number; title: string; body: string; updatedBy: string; updatedAt: string };
const empty = { title: '', body: '' };

export default function Page() {
  const { data, live, loading, reload } = useLive<K[]>('knowledge');
  const { manager } = useMe();
  const [f, setF] = useState(empty);
  const [edit, setEdit] = useState<number | null>(null);
  const [msg, setMsg] = useState('');

  async function save(e: React.FormEvent) {
    e.preventDefault(); setMsg('');
    const body = { title: f.title.trim(), body: f.body.trim() };
    const r = edit ? await post(`knowledge/${edit}/update`, body) : await post('knowledge', body);
    if (!r.ok) { setMsg(`Không lưu được (mã ${r.status}). Tiêu đề 1–120 ký tự, nội dung 1–2000 ký tự.`); return; }
    setF(empty); setEdit(null); reload();
  }
  async function remove(k: K) {
    if (!window.confirm(`Xóa bài "${k.title}"?`)) return;
    setMsg('');
    const r = await post(`knowledge/${k.id}/delete`);
    if (!r.ok) { setMsg(`Không xóa được (mã ${r.status}).`); return; }
    if (edit === k.id) { setEdit(null); setF(empty); }
    reload();
  }
  function startEdit(k: K) { setEdit(k.id); setF({ title: k.title, body: k.body }); setMsg(''); }

  return (<>
    <Title t="Tri thức kỹ thuật" s="Bot tra các bài này bằng công cụ tra cứu và chỉ trả lời kỹ thuật theo nội dung tìm được. Không có bài phù hợp thì nói chưa có thông tin và chuyển người. Chỉ Quản lý được thêm, sửa, xóa." />
    <Source live={live} loading={loading} />
    {manager && (
      <form onSubmit={save} className="card mb-4 grid gap-3 p-4">
        <label className="text-sm">Tiêu đề<input className={inputCls} value={f.title} onChange={e => setF({ ...f, title: e.target.value })} maxLength={120} required /></label>
        <label className="text-sm">Nội dung<textarea className={inputCls} rows={5} value={f.body} onChange={e => setF({ ...f, body: e.target.value })} maxLength={2000} required /></label>
        <div className="flex items-center gap-2">
          <button className="rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-fg">{edit ? 'Lưu thay đổi' : 'Thêm bài'}</button>
          {edit && <button type="button" onClick={() => { setEdit(null); setF(empty); }} className="rounded-lg border px-4 py-2 text-sm">Hủy sửa</button>}
          <span className="ml-auto text-xs text-muted-fg">{f.body.length}/2000</span>
        </div>
      </form>)}
    {msg && <div role="alert" className="mb-3 text-sm text-danger">{msg}</div>}
    {!loading && !live && <div role="alert" className="mb-4 rounded-lg border border-danger/40 bg-danger/10 px-3 py-2 text-sm"><b>Không tải được tri thức.</b> Kiểm tra backend đang chạy và bạn đã đăng nhập, rồi tải lại trang.</div>}
    {live && data && (
      <section className="card divide-y">
        {data.length === 0 && <div className="p-4 text-sm">Chưa có bài tri thức nào.</div>}
        {data.map(k => (
          <div key={k.id} className="p-4">
            <div className="flex flex-wrap items-start gap-2">
              <div className="min-w-56 flex-1">
                <div className="font-medium">{k.title}</div>
                <div className="text-xs text-muted-fg">Cập nhật {(k.updatedAt ?? '').replace('T', ' ').slice(0, 16)} · {k.updatedBy}</div>
              </div>
              {manager && <div className="flex gap-2"><button onClick={() => startEdit(k)} className="rounded-lg border px-3 py-1 text-sm">Sửa</button><button onClick={() => remove(k)} className="rounded-lg border px-3 py-1 text-sm text-danger">Xóa</button></div>}
            </div>
            <p className="mt-2 whitespace-pre-wrap text-sm">{k.body}</p>
          </div>))}
      </section>)}
  </>);
}
