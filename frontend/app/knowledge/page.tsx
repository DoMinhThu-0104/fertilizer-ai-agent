import { Title, Pain, Badge } from '@/components/ui';
import { kb, unanswered } from '@/lib/mock';
export default function Page() {
  return (<>
    <Title t="Tri thức kỹ thuật" s="Bot chỉ trả lời kỹ thuật dựa trên bài đã duyệt và trích nguồn. Không có bài phù hợp thì chuyển người." right={<button className="btn btn-primary">Thêm bài</button>} />
    <Pain basis="survey" evidence="Cùng một người bán công bố số liệu khác nhau ở các thời điểm (độ ẩm 18% và 20%, hữu cơ 40% và 50%); có AI né số liệu.">Câu trả lời sai về liều bón gây hại cho mùa vụ. Bài cũ bị đánh dấu để rà lại, câu hỏi bot không trả lời được hiện thành việc cần viết.</Pain>
    <div className="grid gap-4 lg:grid-cols-3">
      <section className="card divide-y lg:col-span-2">{kb.map(k => (<div key={k.id} className="flex flex-wrap items-center gap-2 p-4"><div className="min-w-56 flex-1"><div className="font-medium">{k.title}</div><div className="text-xs text-muted-fg">{k.id} · cập nhật {k.updated} · được trích {k.cites} lần</div></div>
        {k.stale && <Badge c="amber">Quá 3 tháng, cần rà</Badge>}<Badge c={k.status === 'Đã duyệt' ? 'green' : 'blue'}>{k.status}</Badge></div>))}</section>
      <section className="card p-4"><h2 className="mb-2 font-semibold">Khách hỏi mà chưa có bài</h2><ul className="space-y-2 text-sm">{unanswered.map(u => <li key={u} className="flex items-center gap-2"><span className="flex-1">{u}</span><button className="btn !min-h-8 !px-2 text-xs">Viết bài</button></li>)}</ul></section>
    </div></>);
}
