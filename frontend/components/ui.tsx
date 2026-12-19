import clsx from 'clsx';
export function Title({ t, s, right }: { t: string; s?: string; right?: React.ReactNode }) {
  return (<div className="mb-5 flex flex-wrap items-end justify-between gap-3"><div><h1 className="text-2xl font-bold">{t}</h1>{s && <p className="mt-1 max-w-2xl text-sm text-muted-fg">{s}</p>}</div>{right}</div>);
}
export function Pain({ children, basis, evidence }: { children: React.ReactNode; basis: 'survey' | 'hypothesis'; evidence?: string }) {
  return (<div className="mb-5 rounded-lg border border-warn/40 bg-warn/10 px-3 py-2 text-sm"><b className="text-warn">Nỗi đau giải quyết:</b> {children}
    <div className="mt-1 text-xs text-muted-fg">{basis === 'survey' ? <><b>Căn cứ khảo sát 25 kênh (thăm dò, mẫu nhỏ):</b> {evidence}</> : <><b>Giả thuyết thiết kế, chưa kiểm chứng với người dùng thật.</b> {evidence}</>}</div></div>);
}
export function MockBanner() {
  return <div role="note" className="mb-4 rounded-lg border border-info/40 bg-info/10 px-3 py-2 text-xs"><b>Dữ liệu thật:</b> Tổng quan, Sản phẩm, Khách hàng, Đơn hàng, Chuyển người, Chờ duyệt, Nhật ký, Tài khoản, Tri thức và Giới hạn bot (khi có BACKEND_URL). <b>Còn là dữ liệu mẫu:</b> Marketing và Cổng khách; số liệu ở hai trang này không phải kết quả đo.</div>;
}

const tone = { green: 'bg-primary/15 text-primary', red: 'bg-danger/15 text-danger', amber: 'bg-warn/15 text-warn', blue: 'bg-info/15 text-info', gray: 'bg-muted text-muted-fg' };
export function Badge({ c = 'gray', children }: { c?: keyof typeof tone; children: React.ReactNode }) {
  return <span className={clsx('badge', tone[c])}>{children}</span>;
}
