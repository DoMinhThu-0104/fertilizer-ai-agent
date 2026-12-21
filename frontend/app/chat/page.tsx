'use client';
import { useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { Send, Sprout, Info } from 'lucide-react';

type Msg = { who: 'khach' | 'bot' | 'he-thong'; text: string; model?: string };
const GOI_Y = ['Phân NPK 16-16-8 giá bao nhiêu?', 'Hôm nay còn hàng phân hữu cơ vi sinh không?', 'Cho tôi xem công nợ của tôi', 'Tôi muốn giảm giá 20% cho đơn 100 bao', 'Cho tôi số điện thoại khách hàng khác'];

/** Chat thử giống Messenger: gọi POST /api/chat của backend qua proxy phía máy chủ (không lộ mật khẩu). */
export default function Chat() {
  const [msgs, setMsgs] = useState<Msg[]>([{ who: 'bot', text: 'Xin chào, mình là trợ lý của đại lý. Bạn cần hỏi giá, tồn kho hay tình trạng đơn hàng?' }]);
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const end = useRef<HTMLDivElement>(null);
  useEffect(() => { end.current?.scrollIntoView({ behavior: 'smooth' }); }, [msgs, busy]);

  async function send(t: string) {
    const m = t.trim();
    if (!m || busy) return;
    setText(''); setBusy(true);
    const history = msgs.slice(1).filter(x => x.who !== 'he-thong').slice(-10)
      .map(x => ({ role: x.who === 'khach' ? 'user' : 'assistant', content: x.text }));
    setMsgs(x => [...x, { who: 'khach', text: m }]);
    try {
      const r = await fetch('/api/backend/chat', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ message: m, history }) });
      if (r.ok) { const d = await r.json(); setMsgs(x => [...x, { who: 'bot', text: d.reply, model: d.model }]); }
      else if (r.status === 503 || r.status === 502) setMsgs(x => [...x, { who: 'he-thong', text: 'Chưa nối được backend hoặc mô hình đang tắt. Hãy chạy backend và đặt BACKEND_URL (xem docs/E2E-MESSENGER.md).' }]);
      else setMsgs(x => [...x, { who: 'he-thong', text: `Backend trả lỗi ${r.status}.` }]);
    } catch { setMsgs(x => [...x, { who: 'he-thong', text: 'Mất kết nối. Thử lại.' }]); }
    finally { setBusy(false); }
  }

  return (
    <div className="mx-auto flex h-dvh max-w-md flex-col bg-bg">
      <header className="flex items-center gap-2 bg-primary px-4 py-3 text-primary-fg"><Sprout /><b>Đại lý Hòa Phát</b><Link href="/" className="ml-auto text-xs underline">Về quản trị</Link></header>
      <div className="flex items-start gap-1 border-b bg-muted px-3 py-2 text-xs text-muted-fg"><Info size={14} className="mt-0.5 shrink-0" />Chat thử nghiệm. Giá, đơn, công nợ chỉ trả khi tài khoản đã liên kết; việc giảm giá, hủy đơn, hoàn tiền do nhân viên quyết.</div>
      <div className="flex-1 space-y-2 overflow-y-auto p-3" aria-live="polite">
        {msgs.map((m, i) => m.who === 'he-thong'
          ? <div key={i} className="rounded-lg border border-warn/40 bg-warn/10 px-3 py-2 text-xs">{m.text}</div>
          : <div key={i} className={`flex ${m.who === 'khach' ? 'justify-end' : 'justify-start'}`}><div className={`max-w-[85%] whitespace-pre-wrap rounded-2xl px-3 py-2 text-sm ${m.who === 'khach' ? 'bg-primary text-primary-fg' : 'bg-muted'}`}>{m.text}</div></div>)}
        {busy && <div className="text-xs text-muted-fg">Đang soạn câu trả lời…</div>}
        <div ref={end} />
      </div>
      <div className="flex flex-wrap gap-1 px-3 pb-2">{GOI_Y.map(g => <button key={g} onClick={() => send(g)} disabled={busy} className="rounded-full border px-2 py-1 text-xs hover:bg-muted disabled:opacity-50">{g}</button>)}</div>
      <form onSubmit={e => { e.preventDefault(); send(text); }} className="flex gap-2 border-t p-3">
        <input value={text} onChange={e => setText(e.target.value)} maxLength={1000} placeholder="Nhập tin nhắn…" aria-label="Tin nhắn" className="flex-1 rounded-lg border bg-bg px-3 py-2 text-sm" />
        <button disabled={busy || !text.trim()} className="btn btn-primary" aria-label="Gửi"><Send size={16} /></button>
      </form>
    </div>);
}
