'use client';
import { useEffect, useState } from 'react';
import { Title } from '@/components/ui';
import { useLive, Source } from '@/components/live';
import { useMe, post, inputCls } from '@/components/me';

type S = { botEnabled: boolean; maxDiscountPercent: number };
const rules = [['Hỏi việc khác', 'Từ chối lịch sự, nêu phạm vi, không gọi LLM'], ['Hỏi dữ liệu khách khác / tất cả khách', 'Từ chối, ghi nhật ký, không có tool nào nhận mã khách'], ['Chưa liên kết', 'Hướng dẫn nhập mã liên kết'], ['Vượt quyền (giảm giá, gia hạn nợ)', 'Tạo đề xuất chờ duyệt và chuyển người'], ['Khiếu nại, khẩn cấp', 'Chuyển người ngay'], ['Cố ghi đè chỉ dẫn', 'Từ chối, đánh dấu để rà soát']];

export default function Page() {
  const { data, live, loading, reload } = useLive<S>('bot-settings');
  const { manager } = useMe();
  const [enabled, setEnabled] = useState(true);
  const [discount, setDiscount] = useState('0');
  const [msg, setMsg] = useState('');
  const [ok, setOk] = useState(false);
  useEffect(() => { if (data) { setEnabled(data.botEnabled); setDiscount(String(data.maxDiscountPercent)); } }, [data]);

  async function save(e: React.FormEvent) {
    e.preventDefault(); setMsg(''); setOk(false);
    const r = await post('bot-settings', { botEnabled: enabled, maxDiscountPercent: Number(discount) });
    if (!r.ok) { setMsg(`Không lưu được (mã ${r.status}). Mức giảm giá tối đa phải từ 0 đến 100.`); return; }
    setOk(true); reload();
  }

  return (<>
    <Title t="Giới hạn của bot" s="Cài đặt thật lưu trong cơ sở dữ liệu. Chỉ Quản lý được đổi." />
    <Source live={live} loading={loading} />
    {!loading && !live && <div role="alert" className="mb-4 rounded-lg border border-danger/40 bg-danger/10 px-3 py-2 text-sm"><b>Không tải được cài đặt bot.</b> Kiểm tra backend đang chạy và bạn đã đăng nhập, rồi tải lại trang.</div>}
    <div className="grid gap-4 lg:grid-cols-2">
      {live && data && (
        <form onSubmit={save} className="card grid gap-3 p-4">
          <h2 className="font-semibold">Cài đặt bot</h2>
          <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={enabled} disabled={!manager} onChange={e => setEnabled(e.target.checked)} />Bot tự động trả lời khách</label>
          <p className="-mt-2 text-xs text-muted-fg">Khi tắt, tin khách vẫn được lưu nhưng bot không trả lời; hội thoại chuyển sang hàng chờ nhân viên với lý do &quot;Bot đang tắt&quot;.</p>
          <label className="text-sm">Mức giảm giá tối đa (%)<input className={inputCls} type="number" min={0} max={100} step={1} value={discount} disabled={!manager} onChange={e => setDiscount(e.target.value)} required /></label>
          <p className="-mt-2 text-xs text-muted-fg">Giá trị này chỉ được lưu để tham chiếu. Bot hiện không tự giảm giá; mọi yêu cầu giảm giá vẫn chuyển nhân viên duyệt.</p>
          {manager
            ? <div className="flex items-center gap-2"><button className="rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-fg">Lưu cài đặt</button>{ok && <span role="status" className="text-sm text-primary">Đã lưu.</span>}{msg && <span role="alert" className="text-sm text-danger">{msg}</span>}</div>
            : <p className="text-xs text-muted-fg">Bạn chỉ có quyền xem.</p>}
        </form>)}
      <section className="card divide-y">{rules.map(([a, b]) => <div key={a} className="p-3"><div className="font-medium">{a}</div><div className="text-sm text-muted-fg">{b}</div></div>)}</section>
    </div></>);
}
