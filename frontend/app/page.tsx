import Link from 'next/link';
import { AlertTriangle, Bot, Clock, ShieldX } from 'lucide-react';
import { Title, Pain, Badge } from '@/components/ui';
import { WeekChart } from '@/components/charts';
import { handoffs, approvals } from '@/lib/mock';
export default function Home() {
  const late = handoffs.filter(h => h.status !== 'xong' && h.waitMin > h.sla);
  const kpi = [
    { l: 'Bot tự xử lý (số mẫu)', v: '86%', i: Bot, c: 'text-primary' },
    { l: 'Quá hạn phản hồi', v: String(late.length), i: Clock, c: 'text-danger' },
    { l: 'Chờ người duyệt', v: String(approvals.length), i: AlertTriangle, c: 'text-warn' },
    { l: 'Yêu cầu bị chặn (số mẫu)', v: '17', i: ShieldX, c: 'text-info' },
  ];
  return (<>
    <Title t="Tổng quan hôm nay" s="Việc cần người làm ngay nằm ở đầu trang, số liệu bot nằm dưới." />
    <Pain basis="survey" evidence="Trong 25 người bán, 10 chưa trả lời đến 11:40 ngày 15/12; người thật trả lời từ 1 phút đến hơn 12 giờ.">Chủ cửa hàng không biết khách nào đang chờ lâu. Cảnh báo quá hạn hiện trước mọi biểu đồ.</Pain>
    {late.length > 0 && <Link href="/handoff" className="mb-5 flex items-center gap-3 rounded-xl border border-danger/40 bg-danger/10 p-4"><AlertTriangle className="text-danger" /><div><b>{late.length} khách đã chờ quá hạn.</b> <span className="text-sm text-muted-fg">{late.map(h => h.customer).join(', ')}</span></div><span className="btn btn-danger ml-auto">Xử lý</span></Link>}
    <div className="mb-5 grid grid-cols-2 gap-3 lg:grid-cols-4">{kpi.map(k => <div key={k.l} className="card p-4"><k.i className={k.c} size={20} /><div className="mt-2 text-3xl font-bold">{k.v}</div><div className="text-sm text-muted-fg">{k.l}</div></div>)}</div>
    <div className="grid gap-4 lg:grid-cols-3">
      <section className="card p-4 lg:col-span-2"><h2 className="mb-2 font-semibold">Tin nhắn 7 ngày (số mẫu)</h2><WeekChart /></section>
      <section className="card p-4"><h2 className="mb-3 font-semibold">Lý do chuyển người (số mẫu)</h2>
        {[['Công nợ / hạn mức', 38], ['Ngoài tri thức kỹ thuật', 27], ['Khiếu nại, hoàn tiền', 21], ['Đổi đơn sau xuất kho', 14]].map(([n, p]) => (
          <div key={n as string} className="mb-3"><div className="flex justify-between text-sm"><span>{n}</span><span>{p}%</span></div><div className="mt-1 h-2 rounded bg-muted"><div className="h-2 rounded bg-primary" style={{ width: `${p}%` }} /></div></div>))}
        <Badge c="gray">Ví dụ minh họa gợi ý; chưa có số đo thật</Badge></section>
    </div></>);
}
