'use client';
import { Title, Pain, Badge } from '@/components/ui';
import { handoffs } from '@/lib/mock';
import { useLive, Source } from '@/components/live';

type Item = { id: number; pageId: string; senderId: string; reason: string; handoffAt: string; lastMessageAt: string };
const REASON: Record<string, string> = { KHACH_YEU_CAU: 'Khách xin gặp người', GIAM_GIA: 'Đòi giảm giá', HUY_DON: 'Hủy đơn', HOAN_TIEN: 'Hoàn tiền', KHIEU_NAI: 'Khiếu nại', BOT_TAT: 'Bot đang tắt', KHAC: 'Khác' };
const mins = (iso: string) => Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60000));
const SLA = 15;

export default function Page() {
  const { data, live, loading, reload } = useLive<Item[]>('handoffs');
  async function back(id: number) {
    const r = await fetch(`/api/backend/handoffs/${id}/return-to-ai`, { method: 'POST' });
    if (r.ok) reload();
  }
  const sorted = [...handoffs].sort((a, b) => (b.waitMin - b.sla) - (a.waitMin - a.sla));
  return (<>
    <Title t="Khách cần người trả lời" s="Sắp theo thời gian chờ. Mỗi thẻ có lý do bot chuyển." />
    <Source live={live} loading={loading} />
    <Pain basis="survey" evidence="Một số kênh chỉ xin số điện thoại hoặc hẹn hôm sau; có kênh trả lời sau hơn 12 giờ.">Khách bị bot từ chối rồi không ai nhận. Mỗi ca có hạn phản hồi và đồng hồ chờ.</Pain>
    {live && data ? (
      data.length === 0 ? <p className="card p-4 text-sm">Không có ca nào đang chờ.</p> :
      <div className="grid gap-3 lg:grid-cols-2">{data.map(h => { const w = mins(h.handoffAt); const late = w > SLA; return (
        <article key={h.id} className={`card p-4 ${late ? 'border-danger/60' : ''}`}>
          <div className="flex items-center gap-2"><b>Khách …{h.senderId.slice(-4)}</b><Badge c="gray">{REASON[h.reason] ?? h.reason}</Badge><span className={`ml-auto text-sm font-semibold ${late ? 'text-danger' : 'text-muted-fg'}`}>{w}′ / {SLA}′</span></div>
          <div className="mt-3 flex items-center gap-2"><button className="btn" onClick={() => back(h.id)}>Trả về cho AI</button><span className="ml-auto text-xs text-muted-fg">#{h.id}</span></div>
        </article>); })}</div>
    ) : !loading && (
      <div className="grid gap-3 lg:grid-cols-2">{sorted.map(h => { const late = h.waitMin > h.sla; return (
        <article key={h.id} className={`card p-4 ${late ? 'border-danger/60' : ''}`}>
          <div className="flex items-center gap-2"><b>{h.customer}</b><Badge c="gray">{h.topic}</Badge><span className={`ml-auto text-sm font-semibold ${late ? 'text-danger' : 'text-muted-fg'}`}>{h.waitMin}′ / {h.sla}′</span></div>
          <p className="mt-2 rounded-lg bg-muted p-3 text-sm">“{h.last}”</p>
          <p className="mt-2 text-xs text-muted-fg">Bot chuyển vì: {h.reason}</p>
        </article>); })}</div>
    )}
  </>);
}
