'use client';

import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import Link from 'next/link';
import { Bot, Hand, RefreshCw, RotateCcw, Search, UserRound } from 'lucide-react';
import { Badge, ConfirmModal, EmptyState, ReturnNoticeOption, returnNote, Skeleton, Title } from '@/components/ui';
import { useLive, Source } from '@/components/live';

type Conv = {
  id: number; senderId: string; status: 'AI' | 'NGUOI' | string; handoffReason: string | null;
  lastMessageAt: string; lastDirection: 'IN' | 'OUT' | null; lastBody: string | null;
  customerName: string | null; failedReplies: number; pendingReplies: number;
};
type Need = { crop: string | null; location: string | null; quantity: string | null; product: string | null; note: string | null };
type Msg = { direction: 'IN' | 'OUT' | string; body: string; sentAt: string; replyStatus: string | null };
type Filter = 'all' | 'AI' | 'NGUOI' | 'loi';

const FILTERS: { k: Filter; label: string }[] = [
  { k: 'all', label: 'Tất cả' },
  { k: 'AI', label: 'AI đang trả lời' },
  { k: 'NGUOI', label: 'Nhân viên xử lý' },
  { k: 'loi', label: 'Bot trả lời lỗi' },
];

const REPLY: Record<string, { label: string; c: 'gray' | 'amber' | 'red' | 'green' }> = {
  PENDING: { label: 'Chờ bot trả lời', c: 'amber' },
  PROCESSING: { label: 'Bot đang soạn', c: 'amber' },
  FAILED: { label: 'Bot trả lời lỗi', c: 'red' },
  EXPIRED: { label: 'Quá 24 giờ, không trả lời', c: 'red' },
};

const who = (c: Conv) => c.customerName ?? `Khách …${c.senderId.slice(-4)}`;
const ago = (iso: string) => {
  const m = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60000));
  if (m < 1) return 'vừa xong';
  if (m < 60) return `${m} phút`;
  if (m < 1440) return `${Math.round(m / 60)} giờ`;
  return new Date(iso).toLocaleDateString('vi-VN');
};
const timeStr = (iso: string) => new Date(iso).toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' });

/** Trên màn hình hẹp, khung chi tiết nằm dưới danh sách: cuộn tới đó sau khi chọn. */
function revealOnSmallScreen(el: HTMLElement | null) {
  if (!el || !window.matchMedia('(max-width: 1023px)').matches) return;
  requestAnimationFrame(() => el.scrollIntoView({ behavior: 'smooth', block: 'start' }));
}

/** Hộp thư mọi hội thoại Messenger: xem bot đang trả lời gì, tiếp nhận khi cần, cho bot thử lại tin lỗi. */
export default function InboxPage() {
  const { data, live, loading, reload } = useLive<Conv[]>('conversations?limit=100', 10000);
  const [filter, setFilter] = useState<Filter>('all');
  const [q, setQ] = useState('');
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const detailRef = useRef<HTMLElement>(null);
  const [messages, setMessages] = useState<Msg[]>([]);
  const [need, setNeed] = useState<Need | null>(null);
  const [msgLoading, setMsgLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ ok: boolean; text: string } | null>(null);
  const [confirm, setConfirm] = useState<'takeover' | 'return' | null>(null);
  const [notifyOnReturn, setNotifyOnReturn] = useState(true);

  // /inbox?c=<id>: mở sẵn hội thoại (vd. từ Cổng khách chế độ nhân viên).
  useEffect(() => {
    const c = Number(new URLSearchParams(window.location.search).get('c'));
    if (Number.isInteger(c) && c > 0) setSelectedId(c);
  }, []);

  const all = data ?? [];
  const items = useMemo(() => {
    const needle = q.trim().toLowerCase();
    return all.filter(c =>
      (filter === 'all' || (filter === 'loi' ? c.failedReplies > 0 : c.status === filter)) &&
      (!needle || who(c).toLowerCase().includes(needle) || (c.lastBody ?? '').toLowerCase().includes(needle)));
  }, [all, filter, q]);
  const selected = all.find(c => c.id === selectedId) ?? null;

  const loadMessages = useCallback(async (id: number, silent = false) => {
    if (!silent) setMsgLoading(true);
    try {
      const r = await fetch(`/api/backend/conversations/${id}/messages`, { cache: 'no-store' });
      if (r.ok) {
        const j = (await r.json()) as Msg[];
        setMessages(Array.isArray(j) ? j : []);
      }
      const n = await fetch(`/api/backend/conversations/${id}/need`, { cache: 'no-store' });
      setNeed(n.ok ? ((await n.json()) as Need) : null);
    } finally {
      setMsgLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!selectedId) { setMessages([]); setNeed(null); return; }
    loadMessages(selectedId);
    const t = setInterval(() => { if (document.visibilityState === 'visible') loadMessages(selectedId, true); }, 8000);
    return () => clearInterval(t);
  }, [selectedId, loadMessages]);

  async function act(path: string, ok: string, fail: string) {
    if (!selected) return;
    setBusy(true);
    setFeedback(null);
    try {
      const r = await fetch(`/api/backend/conversations/${selected.id}/${path}`, { method: 'POST' });
      const j = await r.json().catch(() => ({}));
      if (r.ok) {
        setFeedback({ ok: true, text: typeof j.requeued === 'number' ? `${ok} (${j.requeued} tin).` : ok });
        reload();
        loadMessages(selected.id, true);
      } else {
        setFeedback({ ok: false, text: fail });
      }
    } finally {
      setBusy(false);
      setConfirm(null);
    }
  }

  async function returnToAi() {
    if (!selected) return;
    setBusy(true);
    const r = await fetch(`/api/backend/handoffs/${selected.id}/return-to-ai`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ notifyCustomer: notifyOnReturn }),
    });
    const body = r.ok ? await r.json().catch(() => ({})) : null;
    setBusy(false);
    setConfirm(null);
    setFeedback(r.ok
      ? { ok: true, text: `Đã trả hội thoại về cho AI.${returnNote(notifyOnReturn, body?.notified === true)}` }
      : { ok: false, text: 'Không trả được hội thoại về AI.' });
    reload();
    loadMessages(selected.id, true);
  }

  const counts = {
    all: all.length,
    AI: all.filter(c => c.status === 'AI').length,
    NGUOI: all.filter(c => c.status === 'NGUOI').length,
    loi: all.filter(c => c.failedReplies > 0).length,
  };

  return (
    <>
      <Title
        t="Hội thoại Messenger"
        s="Mọi cuộc trò chuyện của khách với Fanpage. Tự làm mới mỗi 10 giây. Tiếp nhận để tắt bot cho riêng hội thoại đó và trả lời ở trang Chuyển người."
        right={<button className="btn" onClick={() => { reload(); if (selectedId) loadMessages(selectedId); }}><RefreshCw size={15} />Làm mới</button>}
      />
      <Source live={live} loading={loading} />

      {feedback && (
        <div role="status" className={`mb-4 rounded-xl border px-3.5 py-2 text-xs font-medium ${feedback.ok ? 'border-primary/40 bg-primary/10' : 'border-danger/40 bg-danger/10 text-danger'}`}>
          {feedback.text}
        </div>
      )}

      {loading && (
        <div className="grid gap-4 lg:grid-cols-12">
          <div className="space-y-2 lg:col-span-5"><Skeleton className="h-16 w-full" /><Skeleton className="h-16 w-full" /><Skeleton className="h-16 w-full" /></div>
          <Skeleton className="h-96 w-full lg:col-span-7" />
        </div>
      )}

      {!loading && !live && (
        <EmptyState title="Không tải được hội thoại từ backend" description="Kiểm tra backend đang chạy (Render có thể đang khởi động, chờ khoảng một phút) và bạn đã đăng nhập." />
      )}

      {!loading && live && (
        <div className="grid gap-4 lg:grid-cols-12">
          <div className="lg:col-span-5">
            <div className="mb-2 flex flex-wrap gap-1.5">
              {FILTERS.map(f => (
                <button key={f.k} type="button" onClick={() => setFilter(f.k)}
                  className={`rounded-full border px-2.5 py-1 text-xs ${filter === f.k ? 'border-primary bg-primary/15 font-semibold text-primary' : 'hover:bg-surface-elevated'}`}>
                  {f.label} <span className="text-muted-fg">{counts[f.k]}</span>
                </button>
              ))}
            </div>
            <label className="mb-2 flex items-center gap-2 rounded-lg border bg-card px-3">
              <Search size={14} className="text-muted-fg" />
              <input value={q} onChange={e => setQ(e.target.value)} placeholder="Tìm theo tên khách hoặc nội dung…" aria-label="Tìm hội thoại" className="h-9 flex-1 bg-transparent text-sm outline-none" />
            </label>
            {items.length === 0 ? (
              <EmptyState title="Không có hội thoại phù hợp" description={all.length === 0 ? 'Khi khách nhắn Fanpage, hội thoại sẽ hiện ở đây.' : 'Thử bộ lọc khác.'} />
            ) : (
              <div className="max-h-[620px] space-y-2 overflow-y-auto pr-1">
                {items.map(c => (
                  <button key={c.id} type="button" onClick={() => { setSelectedId(c.id); setFeedback(null); revealOnSmallScreen(detailRef.current); }}
                    className={`card block w-full p-3 text-left transition-colors ${selectedId === c.id ? 'border-primary ring-1 ring-primary/40' : 'hover:bg-surface-elevated'}`}>
                    <div className="flex items-center gap-2">
                      {c.status === 'AI' ? <Bot size={15} className="text-primary" /> : <UserRound size={15} className="text-info" />}
                      <b className="truncate text-sm">{who(c)}</b>
                      <span className="ml-auto shrink-0 text-[11px] text-muted-fg">{ago(c.lastMessageAt)}</span>
                    </div>
                    <p className="mt-1 truncate text-xs text-muted-fg">
                      {c.lastDirection === 'OUT' ? 'Đã trả lời: ' : ''}{c.lastBody ?? '(chưa có tin)'}
                    </p>
                    <div className="mt-1.5 flex flex-wrap gap-1.5">
                      <Badge c={c.status === 'AI' ? 'green' : 'blue'}>{c.status === 'AI' ? 'AI' : 'Nhân viên'}</Badge>
                      {c.pendingReplies > 0 && <Badge c="amber">Chờ trả lời {c.pendingReplies}</Badge>}
                      {c.failedReplies > 0 && <Badge c="red">Lỗi {c.failedReplies}</Badge>}
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>

          <section ref={detailRef} className="card flex h-[75dvh] scroll-mt-20 flex-col overflow-hidden lg:col-span-7 lg:h-[660px]">
            {!selected ? (
              <div className="grid flex-1 place-items-center p-6 text-center text-sm text-muted-fg">Chọn một hội thoại bên trái để xem tin nhắn.</div>
            ) : (
              <>
                <div className="flex flex-wrap items-center gap-2 border-b px-4 py-3">
                  <div className="min-w-0">
                    <div className="truncate text-sm font-bold">{who(selected)} <span className="font-normal text-muted-fg">(#{selected.id})</span></div>
                    <div className="text-xs text-muted-fg">{selected.status === 'AI' ? 'Bot AI đang tự trả lời' : 'Nhân viên đang xử lý, bot không trả lời'}{selected.customerName ? ' · đã liên kết tài khoản' : ' · chưa liên kết tài khoản'}</div>
                  </div>
                  <div className="ml-auto flex flex-wrap gap-2">
                    {selected.failedReplies > 0 && selected.status === 'AI' && (
                      <button className="btn" disabled={busy} onClick={() => act('retry', 'Đã đưa tin lỗi vào hàng đợi để bot trả lời lại', 'Không thử lại được.')}>
                        <RotateCcw size={14} />Bot trả lời lại
                      </button>
                    )}
                    {selected.status === 'AI' ? (
                      <button className="btn btn-primary" disabled={busy} onClick={() => setConfirm('takeover')}><Hand size={14} />Tiếp nhận</button>
                    ) : (
                      <>
                        <Link href="/handoff" className="btn btn-primary">Trả lời khách</Link>
                        <button className="btn" disabled={busy} onClick={() => setConfirm('return')}><Bot size={14} />Trả về AI</button>
                      </>
                    )}
                  </div>
                </div>
                {need && (need.crop || need.location || need.quantity || need.product || need.note) && (
                  <div className="flex flex-wrap gap-x-4 gap-y-1 border-b bg-primary/5 px-4 py-2 text-xs">
                    <span className="font-semibold">Nhu cầu bot ghi lại:</span>
                    {need.crop && <span>Cây: {need.crop}</span>}
                    {need.location && <span>Nơi giao: {need.location}</span>}
                    {need.quantity && <span>Số lượng: {need.quantity}</span>}
                    {need.product && <span>Quan tâm: {need.product}</span>}
                    {need.note && <span>Ghi chú: {need.note}</span>}
                  </div>
                )}
                <div className="flex-1 space-y-2.5 overflow-y-auto bg-bg/50 p-4">
                  {msgLoading ? (
                    <div className="space-y-2"><Skeleton className="h-10 w-2/3" /><Skeleton className="ml-auto h-10 w-1/2" /></div>
                  ) : messages.length === 0 ? (
                    <p className="text-center text-xs text-muted-fg">Chưa có tin nhắn.</p>
                  ) : messages.map((m, i) => {
                    const out = m.direction === 'OUT';
                    const st = m.replyStatus ? REPLY[m.replyStatus] : undefined;
                    return (
                      <div key={i} className={`flex flex-col ${out ? 'items-end' : 'items-start'}`}>
                        <div className={`max-w-[80%] whitespace-pre-wrap rounded-2xl px-3.5 py-2 text-sm ${out ? 'bg-primary text-primary-fg' : 'border bg-card'}`}>{m.body}</div>
                        <span className="mt-0.5 flex items-center gap-1.5 px-1 text-[10px] text-muted-fg">
                          {out ? 'Bot / Nhân viên' : 'Khách'} · {timeStr(m.sentAt)}
                          {st && <Badge c={st.c}>{st.label}</Badge>}
                        </span>
                      </div>
                    );
                  })}
                </div>
              </>
            )}
          </section>
        </div>
      )}

      <ConfirmModal
        open={confirm === 'takeover'}
        title="Tiếp nhận hội thoại này?"
        message="Bot sẽ ngừng trả lời khách này cho đến khi bạn trả hội thoại về AI. Hội thoại sẽ hiện ở trang Chuyển người để bạn nhắn khách."
        confirmLabel="Tiếp nhận"
        busy={busy}
        onConfirm={() => act('takeover', 'Đã tiếp nhận. Trả lời khách ở trang Chuyển người.', 'Không tiếp nhận được (có thể đã có người tiếp nhận).')}
        onCancel={() => setConfirm(null)}
      />
      <ConfirmModal
        open={confirm === 'return'}
        title="Trả hội thoại về cho AI?"
        message="Bot AI sẽ tiếp tục trả lời tự động các tin nhắn tiếp theo của khách."
        confirmLabel="Trả về AI"
        busy={busy}
        onConfirm={returnToAi}
        onCancel={() => setConfirm(null)}
      >
        <ReturnNoticeOption checked={notifyOnReturn} onChange={setNotifyOnReturn} />
      </ConfirmModal>
    </>
  );
}
