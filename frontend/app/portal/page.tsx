import Link from 'next/link';
import { Package, Wallet, Phone, Sprout, Link2 } from 'lucide-react';
import { orders, products, vnd } from '@/lib/mock';
export default function Portal() {
  const messengerUrl = (process.env.NEXT_PUBLIC_MESSENGER_URL ?? '').trim();
  return (
    <div className="mx-auto min-h-dvh max-w-md bg-bg pb-10">
      <header className="flex items-center gap-2 bg-primary px-4 py-4 text-primary-fg"><Sprout /><b>Đại lý Hòa Phát</b><Link href="/" className="ml-auto text-xs underline">Về quản trị</Link></header>
      <div className="space-y-4 p-4">
        <section className="card p-4"><div className="flex items-center gap-2 text-sm text-muted-fg"><Wallet size={16} />Công nợ của bạn</div><div className="mt-1 text-3xl font-bold">{vnd(48_500_000)}</div>
          <div className="mt-2 h-2 rounded bg-muted"><div className="h-2 rounded bg-warn" style={{ width: '61%' }} /></div><div className="mt-1 text-xs text-muted-fg">61% hạn mức {vnd(80_000_000)}. Cần gia hạn? Nhắn nhân viên, bot không tự quyết.</div></section>
        <section className="card p-4"><h2 className="mb-2 flex items-center gap-2 font-semibold"><Package size={16} />Đơn gần đây</h2>{orders.map(o => <div key={o.id} className="flex items-center justify-between border-t py-2 text-sm first:border-0"><div><div className="font-medium">{o.id} · {o.date}</div><div className="text-xs text-muted-fg">{o.items}</div></div><div className="text-right"><div>{vnd(o.total)}</div><div className={`text-xs ${o.status === 'Đang giao' ? 'text-info' : 'text-muted-fg'}`}>{o.status}</div></div></div>)}</section>
        <section className="card p-4"><h2 className="mb-2 font-semibold">Giá và tồn hôm nay</h2>{products.map(p => <div key={p.name} className="flex items-center justify-between border-t py-2 text-sm first:border-0"><span>{p.name}</span><span className="text-right"><b>{vnd(p.price)}</b><br /><span className={p.stock === 0 ? 'text-danger' : p.stock < 100 ? 'text-warn' : 'text-primary'}>{p.stock === 0 ? 'Hết hàng' : p.stock < 100 ? `Sắp hết (${p.stock})` : 'Còn hàng'}</span></span></div>)}</section>
        {messengerUrl
          ? <a href={messengerUrl} target="_blank" rel="noopener noreferrer" className="btn btn-primary w-full justify-center"><Phone size={16} />Nhắn nhân viên qua Messenger</a>
          : <p className="text-center text-xs text-muted-fg">Chưa cấu hình liên kết Messenger</p>}
        <p className="flex items-center gap-1 text-center text-xs text-muted-fg"><Link2 size={12} />Bạn chỉ thấy dữ liệu của tài khoản đã liên kết.</p>
      </div></div>);
}
