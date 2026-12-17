import { Title, Pain, Badge } from '@/components/ui';
import { handoffs } from '@/lib/mock';
export default function Page() {
  const sorted = [...handoffs].sort((a, b) => (b.waitMin - b.sla) - (a.waitMin - a.sla));
  return (<>
    <Title t="Khách cần người trả lời" s="Sắp theo mức quá hạn. Mỗi thẻ có lý do bot chuyển và câu khách vừa hỏi." />
    <Pain basis="survey" evidence="Một số kênh chỉ xin số điện thoại hoặc hẹn hôm sau; có kênh trả lời sau hơn 12 giờ.">Khách bị bot từ chối rồi không ai nhận. Mỗi ca có người phụ trách, hạn phản hồi và đồng hồ chờ.</Pain>
    <div className="grid gap-3 lg:grid-cols-2">{sorted.map(h => { const late = h.waitMin > h.sla; return (
      <article key={h.id} className={`card p-4 ${late ? 'border-danger/60' : ''}`}>
        <div className="flex items-center gap-2"><b>{h.customer}</b><Badge c="gray">{h.topic}</Badge><span className={`ml-auto text-sm font-semibold ${late ? 'text-danger' : 'text-muted-fg'}`}>{h.waitMin}′ / {h.sla}′</span></div>
        <p className="mt-2 rounded-lg bg-muted p-3 text-sm">“{h.last}”</p>
        <p className="mt-2 text-xs text-muted-fg">Bot chuyển vì: {h.reason}</p>
        <div className="mt-3 flex items-center gap-2">{h.owner ? <Badge c="blue">Đang xử lý: {h.owner}</Badge> : <button className="btn btn-primary">Nhận ca</button>}<button className="btn">Trả lời trên Messenger</button><span className="ml-auto text-xs text-muted-fg">{h.id}</span></div>
      </article>); })}</div></>);
}
