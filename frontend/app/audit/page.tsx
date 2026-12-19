'use client';
import { Title, Pain, Badge } from '@/components/ui';
import { audit } from '@/lib/mock';
import { useLive, Source } from '@/components/live';

type Entry = { id: number; createdAt?: string; at?: string; actor: string; action: string; subject: string | null; detail: string | null };
const c = { REFUSED: 'red', TOOL_CALL: 'gray', PROPOSED: 'amber', APPROVED: 'green', ESCALATED: 'blue' } as const;

export default function Page() {
  const { data, live, loading } = useLive<Entry[]>('audit?limit=100');
  return (<>
    <Title t="Nhật ký kiểm soát" s="Mỗi lần tra cứu, liên kết khách, chuyển người đều được ghi lại." />
    <Source live={live} loading={loading} />
    <Pain basis="hypothesis" evidence="Nhu cầu ghi vết nêu trong yêu cầu đề tài.">Khi có tranh chấp “bot nói gì, ai cho phép”, có bằng chứng ngay, không phải đoán.</Pain>
    {live && data ? (
      <div className="card divide-y">{data.length === 0 && <p className="p-3 text-sm">Chưa có bản ghi.</p>}{data.map(a => (
        <div key={a.id} className="flex flex-wrap items-center gap-3 p-3 text-sm"><span className="w-40 font-mono text-xs text-muted-fg">{(a.createdAt ?? a.at ?? '').replace('T', ' ').slice(0, 19)}</span><Badge c="gray">{a.action}</Badge><span className="min-w-40 flex-1 break-all">{a.actor}</span><span className="text-muted-fg">{a.subject ?? ''} {a.detail ?? ''}</span></div>))}</div>
    ) : !loading && (
      <div className="card divide-y">{audit.map(a => (<div key={a.ref + a.t} className="flex flex-wrap items-center gap-3 p-3 text-sm"><span className="w-20 font-mono text-muted-fg">{a.t}</span><Badge c={c[a.act as keyof typeof c]}>{a.act}</Badge><span className="min-w-52 flex-1">{a.what}</span><span className="text-muted-fg">{a.who}</span><span className="font-mono text-xs text-muted-fg">{a.rule} · {a.ref}</span></div>))}</div>
    )}
  </>);
}
