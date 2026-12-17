import { Title, Pain, Badge } from '@/components/ui';
import { customers, vnd } from '@/lib/mock';
export default function Page() {
  return (<>
    <Title t="Khách hàng đã liên kết Messenger" s="Danh tính lấy từ mã liên kết một lần, không từ nội dung tin nhắn. Khách chỉ xem dữ liệu của chính họ." right={<button className="btn btn-primary">Tạo mã liên kết</button>} />
    <Pain basis="hypothesis" evidence="Dựa trên thiết kế bảo mật: PSID không chứng minh danh tính khách.">Ai cũng có thể nhắn “tôi là đại lý A”. Chỉ khách đã nhập mã do nhân viên cấp mới được tra công nợ.</Pain>
    <div className="card overflow-x-auto"><table className="w-full text-sm"><thead className="bg-muted text-left text-muted-fg"><tr>{['Mã', 'Tên', 'Nhóm', 'Liên kết', 'Công nợ / hạn mức', 'Đơn', 'Hoạt động'].map(h => <th key={h} className="whitespace-nowrap px-3 py-2">{h}</th>)}</tr></thead>
      <tbody>{customers.map(c => (<tr key={c.code} className="border-t"><td className="px-3 py-2">{c.code}</td><td className="px-3 py-2 font-medium">{c.name}</td><td className="px-3 py-2">{c.tier}</td>
        <td className="px-3 py-2">{c.linked ? <Badge c="green">Đã liên kết</Badge> : <Badge c="amber">Chưa liên kết</Badge>}</td>
        <td className="px-3 py-2 whitespace-nowrap">{c.limit ? <>{vnd(c.debt)} / {vnd(c.limit)} <span className={`ml-1 text-xs ${c.debt / c.limit > .6 ? 'text-danger' : 'text-muted-fg'}`}>({Math.round(c.debt / c.limit * 100)}%)</span></> : '—'}</td>
        <td className="px-3 py-2">{c.orders}</td><td className="px-3 py-2 text-muted-fg">{c.last}</td></tr>))}</tbody></table></div></>);
}
