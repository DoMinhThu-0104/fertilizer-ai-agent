'use client';
import { useLive, Source } from '@/components/live';
import { Title, Pain, Badge } from '@/components/ui';
import { approvals } from '@/lib/mock';
import { ActionButtons } from '@/components/actions';
const rc = { thap: 'green', trung_binh: 'amber', cao: 'red' } as const;
type Req = { id: number; conversationId: number | null; kind: string; requestedAt: string };
const KIND: Record<string, string> = { GIAM_GIA: 'Giảm giá', HUY_DON: 'Hủy đơn', HOAN_TIEN: 'Hoàn tiền' };
export default function Page() {
  const { data, live, loading, reload } = useLive<Req[]>('approvals');
  async function decide(id: number, approve: boolean) {
    const r = await fetch(`/api/backend/approvals/${id}/decide`, { method: 'POST', body: JSON.stringify({ approve }) });
    if (r.ok) reload();
  }
  return (<>
    <Title t="Việc bot cần người duyệt" s="Bot chỉ đề xuất; quyết định do tài khoản vai MANAGER. Bản web hiện gọi backend bằng một tài khoản chung nên nhật ký ghi tài khoản đó, chưa ghi từng người." />
    <Source live={live} loading={loading} />
    <Pain basis="survey" evidence="1 kênh dùng Meta AI hứa giao tận nơi, người thật sau đó từ chối vì xa.">Bot không được tự hứa những việc vượt quyền. Mọi việc vượt quyền dừng ở đây để người có quyền duyệt, kèm mức rủi ro và số tiền.</Pain>
    {live && data ? (
      data.length === 0 ? <p className="card p-4 text-sm">Không có yêu cầu nào chờ duyệt.</p> :
      <div className="space-y-3">{data.map(a => (
        <article key={a.id} className="card flex flex-wrap items-center gap-3 p-4">
          <div className="min-w-60 flex-1"><Badge c="blue">{KIND[a.kind] ?? a.kind}</Badge><div className="mt-1 text-sm text-muted-fg">Hội thoại #{a.conversationId} · {a.requestedAt.replace('T', ' ').slice(0, 16)} · phiếu #{a.id}</div></div>
          <button className="btn btn-primary" onClick={() => decide(a.id, true)}>Duyệt</button><button className="btn" onClick={() => decide(a.id, false)}>Từ chối</button>
        </article>))}</div>
    ) : !loading && <div className="space-y-3">{approvals.map(a => (
      <article key={a.id} className="card flex flex-wrap items-center gap-3 p-4">
        <div className="min-w-60 flex-1"><div className="flex items-center gap-2"><Badge c="blue">{a.kind}</Badge><Badge c={rc[a.risk]}>Rủi ro {a.risk === 'cao' ? 'cao' : a.risk === 'thap' ? 'thấp' : 'trung bình'}</Badge></div>
          <div className="mt-1 font-semibold">{a.customer}</div><div className="text-sm text-muted-fg">{a.detail}</div><div className="mt-1 text-xs text-muted-fg">{a.by} · {a.at} · {a.id}</div></div>
        {a.amount && <div className="text-lg font-bold">{a.amount}</div>}
        <ActionButtons first="Duyệt" second="Từ chối" />
      </article>))}</div>}</>);
}
