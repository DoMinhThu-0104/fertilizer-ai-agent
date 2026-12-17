import { Title, Pain, Badge } from '@/components/ui';
import { audit } from '@/lib/mock';
const c = { REFUSED: 'red', TOOL_CALL: 'gray', PROPOSED: 'amber', APPROVED: 'green', ESCALATED: 'blue' } as const;
export default function Page() {
  return (<>
    <Title t="Nhật ký kiểm soát" s="Mỗi hành động của bot hoặc người đều có thời gian, quy tắc áp dụng và người duyệt." right={<button className="btn">Xuất CSV</button>} />
    <Pain basis="hypothesis" evidence="Nhu cầu ghi vết nêu trong yêu cầu đề tài.">Khi có tranh chấp “bot nói gì, ai cho phép”, có bằng chứng ngay, không phải đoán.</Pain>
    <div className="card divide-y">{audit.map(a => (<div key={a.ref + a.t} className="flex flex-wrap items-center gap-3 p-3 text-sm"><span className="w-20 font-mono text-muted-fg">{a.t}</span><Badge c={c[a.act as keyof typeof c]}>{a.act}</Badge><span className="min-w-52 flex-1">{a.what}</span><span className="text-muted-fg">{a.who}</span><span className="font-mono text-xs text-muted-fg">{a.rule} · {a.ref}</span></div>))}</div></>);
}
