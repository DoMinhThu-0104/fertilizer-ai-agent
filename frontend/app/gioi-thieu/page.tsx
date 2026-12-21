import Link from 'next/link';
import { Bot, ClipboardCheck, Headset, Search, ShieldCheck, Sprout, MessageCircle } from 'lucide-react';

export const metadata = {
  title: 'Trợ lý AI chăm sóc khách hàng – Đại lý phân bón',
  description: 'Hỏi giá, tồn kho và đặt hàng qua Messenger. Việc vượt quyền được chuyển nhân viên.',
};

const steps = [
  { t: 'Nhắn Messenger', d: 'Hỏi giá, tồn kho hoặc nhờ tư vấn loại phân phù hợp ngay trên Fanpage.' },
  { t: 'Trợ lý trả lời', d: 'Giá và tồn kho lấy trực tiếp từ hệ thống, không đoán số.' },
  { t: 'Nhân viên xác nhận', d: 'Đặt hàng, giảm giá hay khiếu nại được chuyển cho nhân viên quyết định.' },
];
const features = [
  { i: Search, t: 'Tra giá và tồn kho', d: 'Số liệu đọc từ cơ sở dữ liệu của đại lý.' },
  { i: Headset, t: 'Chuyển nhân viên', d: 'Khách xin gặp người hoặc yêu cầu vượt quyền sẽ được chuyển ngay.' },
  { i: ClipboardCheck, t: 'Quản lý duyệt', d: 'Yêu cầu nhạy cảm đi qua bước duyệt và được ghi nhật ký.' },
  { i: ShieldCheck, t: 'An toàn dữ liệu', d: 'Bot chỉ nói về dữ liệu của chính khách đã liên kết.' },
];

export default function GioiThieu() {
  const messengerUrl = (process.env.NEXT_PUBLIC_MESSENGER_URL ?? '').trim();
  return (
    <div className="min-h-dvh bg-bg text-fg">
      <header className="mx-auto flex max-w-5xl items-center gap-2 px-4 py-4">
        <Sprout className="text-primary" /><b>Đại lý phân bón</b>
        <Link href="/login" className="ml-auto text-sm text-muted-fg underline">Nhân viên đăng nhập</Link>
      </header>

      <section className="mx-auto grid max-w-5xl items-center gap-8 px-4 py-10 md:grid-cols-2">
        <div>
          <h1 className="text-3xl font-bold leading-tight md:text-4xl">Hỏi giá phân bón, nhận câu trả lời ngay trên Messenger</h1>
          <p className="mt-4 text-muted-fg">Trợ lý AI trả lời về sản phẩm, giá và tồn kho 24/7. Khi cần quyết định như giảm giá hay chốt đơn, nhân viên sẽ tiếp nhận.</p>
          <div className="mt-6 flex flex-wrap gap-3">
            {messengerUrl
              ? <a href={messengerUrl} target="_blank" rel="noopener noreferrer" className="btn btn-primary"><MessageCircle size={16} />Nhắn Messenger</a>
              : <span className="text-sm text-muted-fg">Liên kết Messenger chưa được cấu hình.</span>}
            <Link href="/portal" className="btn">Xem cổng khách</Link>
          </div>
        </div>
        <div className="card space-y-2 p-4 text-sm" aria-label="Ví dụ hội thoại minh họa">
          <div className="text-xs text-muted-fg">Ví dụ minh họa (dữ liệu mẫu)</div>
          <div className="ml-auto w-fit max-w-[85%] rounded-2xl bg-primary px-3 py-2 text-primary-fg">NPK 16-16-8 giá bao nhiêu?</div>
          <div className="flex w-fit max-w-[85%] gap-2 rounded-2xl bg-muted px-3 py-2"><Bot size={16} className="mt-0.5 shrink-0" /><span>Dạ, NPK 16-16-8 hiện còn hàng. Bạn cần khoảng bao nhiêu bao để mình ghi nhận giúp?</span></div>
          <div className="ml-auto w-fit max-w-[85%] rounded-2xl bg-primary px-3 py-2 text-primary-fg">Bớt cho mình nhé</div>
          <div className="flex w-fit max-w-[85%] gap-2 rounded-2xl bg-muted px-3 py-2"><Bot size={16} className="mt-0.5 shrink-0" /><span>Mình đã chuyển nhân viên hỗ trợ bạn.</span></div>
        </div>
      </section>

      <section className="mx-auto max-w-5xl px-4 py-8">
        <h2 className="mb-4 text-xl font-semibold">Cách hoạt động</h2>
        <ol className="grid gap-3 md:grid-cols-3">
          {steps.map((s, n) => (
            <li key={s.t} className="card p-4"><div className="mb-1 flex h-7 w-7 items-center justify-center rounded-full bg-primary text-sm font-bold text-primary-fg">{n + 1}</div><b>{s.t}</b><p className="mt-1 text-sm text-muted-fg">{s.d}</p></li>
          ))}
        </ol>
      </section>

      <section className="mx-auto max-w-5xl px-4 py-8">
        <h2 className="mb-4 text-xl font-semibold">Điểm nổi bật</h2>
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {features.map(f => (
            <div key={f.t} className="card p-4"><f.i className="text-primary" size={22} /><b className="mt-2 block">{f.t}</b><p className="mt-1 text-sm text-muted-fg">{f.d}</p></div>
          ))}
        </div>
      </section>

      <footer className="mx-auto max-w-5xl px-4 py-8 text-xs text-muted-fg">
        Đồ án chuyên ngành, chạy trên dữ liệu mẫu do nhóm tạo, không phát hành công khai.
      </footer>
    </div>
  );
}
