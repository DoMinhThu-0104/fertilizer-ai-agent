import { Title, Pain, Badge } from '@/components/ui';
import { approvals } from '@/lib/mock';
import { ActionButtons } from '@/components/actions';
const rc = { thap: 'green', trung_binh: 'amber', cao: 'red' } as const;
export default function Page() {
  return (<>
    <Title t="Việc bot cần người duyệt" s="Bot chỉ đề xuất. Chỉ người có quyền mới bấm duyệt, và tên người duyệt được ghi vào nhật ký." />
    <Pain basis="survey" evidence="1 kênh dùng Meta AI hứa giao tận nơi, người thật sau đó từ chối vì xa.">Bot không được tự hứa những việc vượt quyền. Mọi việc vượt quyền dừng ở đây để người có quyền duyệt, kèm mức rủi ro và số tiền.</Pain>
    <div className="space-y-3">{approvals.map(a => (
      <article key={a.id} className="card flex flex-wrap items-center gap-3 p-4">
        <div className="min-w-60 flex-1"><div className="flex items-center gap-2"><Badge c="blue">{a.kind}</Badge><Badge c={rc[a.risk]}>Rủi ro {a.risk === 'cao' ? 'cao' : a.risk === 'thap' ? 'thấp' : 'trung bình'}</Badge></div>
          <div className="mt-1 font-semibold">{a.customer}</div><div className="text-sm text-muted-fg">{a.detail}</div><div className="mt-1 text-xs text-muted-fg">{a.by} · {a.at} · {a.id}</div></div>
        {a.amount && <div className="text-lg font-bold">{a.amount}</div>}
        <ActionButtons first="Duyệt" second="Từ chối" />
      </article>))}</div></>);
}
