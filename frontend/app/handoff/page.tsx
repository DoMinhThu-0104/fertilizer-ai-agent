'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { RefreshCw, RotateCcw, Send } from 'lucide-react';
import { Badge, ConfirmModal, EmptyState, ReturnNoticeOption, returnNote, Skeleton, Title } from '@/components/ui';
import { useLive, Source } from '@/components/live';

type Item = { id: number; pageId: string; senderId: string; reason: string; handoffAt: string; lastMessageAt: string };
type Msg = { direction: 'IN' | 'OUT' | string; body: string; sentAt: string };

const REASON: Record<string, string> = {
  KHACH_YEU_CAU: 'Khách xin gặp người',
  GIAM_GIA: 'Đòi giảm giá',
  HUY_DON: 'Hủy đơn',
  HOAN_TIEN: 'Hoàn tiền',
  KHIEU_NAI: 'Khiếu nại',
  BOT_TAT: 'Bot đang tắt',
  NV_TIEP_NHAN: 'Nhân viên tiếp nhận',
  KHAC: 'Khác',
};

const SLA = 15;
const mins = (iso: string) => Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60000));
const timeStr = (iso: string) => new Date(iso).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });

/** Trên màn hình hẹp, khung chi tiết nằm dưới danh sách: cuộn tới đó sau khi chọn. */
function revealOnSmallScreen(el: HTMLElement | null) {
  if (!el || !window.matchMedia('(max-width: 1023px)').matches) return;
  requestAnimationFrame(() => el.scrollIntoView({ behavior: 'smooth', block: 'start' }));
}

export default function HandoffPage() {
  const { data, live, loading, reload } = useLive<Item[]>('handoffs', 15000);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const detailRef = useRef<HTMLElement>(null);
  const [messages, setMessages] = useState<Msg[]>([]);
  const [msgLoading, setMsgLoading] = useState(false);
  const [replyText, setReplyText] = useState('');
  const [sending, setSending] = useState(false);
  const [feedback, setFeedback] = useState<{ ok: boolean; text: string } | null>(null);
  const [confirmReturnId, setConfirmReturnId] = useState<number | null>(null);
  const [notifyOnReturn, setNotifyOnReturn] = useState(true);

  const items = data ?? [];
  const selected = items.find(h => h.id === selectedId) ?? items[0] ?? null;

  useEffect(() => {
    if (selected && selected.id !== selectedId) setSelectedId(selected.id);
  }, [selected, selectedId]);

  const loadMessages = useCallback(async (id: number, silent = false) => {
    if (!silent) setMsgLoading(true);
    try {
      const r = await fetch(`/api/backend/conversations/${id}/messages`, { cache: 'no-store' });
      if (r.ok) {
        const j = (await r.json()) as Msg[];
        setMessages(Array.isArray(j) ? j : []);
      }
    } finally {
      setMsgLoading(false);
    }
  }, []);

  useEffect(() => {
    if (live && selected) {
      loadMessages(selected.id);
      const t = setInterval(() => { if (document.visibilityState === 'visible') loadMessages(selected.id, true); }, 10000);
      return () => clearInterval(t);
    }
    setMessages([]);
  }, [live, selected?.id, loadMessages]);

  async function sendReply(e: React.FormEvent) {
    e.preventDefault();
    if (!selected || !replyText.trim()) return;
    setSending(true);
    setFeedback(null);
    try {
      const r = await fetch(`/api/backend/handoffs/${selected.id}/reply`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ text: replyText.trim() }),
      });
      const j = await r.json().catch(() => ({}));
      if (!r.ok) {
        setFeedback({ ok: false, text: j.error ?? `Không gửi được (mã ${r.status})` });
        await loadMessages(selected.id);
        return;
      }
      setReplyText('');
      setFeedback({ ok: true, text: 'Đã gửi tin nhắn qua Messenger.' });
      await loadMessages(selected.id);
    } finally {
      setSending(false);
    }
  }

  async function returnToAi(id: number) {
    const r = await fetch(`/api/backend/handoffs/${id}/return-to-ai`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ notifyCustomer: notifyOnReturn }),
    });
    setConfirmReturnId(null);
    if (r.ok) {
      const body = await r.json().catch(() => ({}));
      setFeedback({ ok: true, text: `Đã trả hội thoại #${id} về cho AI.${returnNote(notifyOnReturn, body?.notified === true)}` });
      setSelectedId(null);
      reload();
    } else {
      setFeedback({ ok: false, text: 'Không thể trả hội thoại về AI.' });
    }
  }

  return (
    <>
      <Title
        t="Khách cần người trả lời"
        s="Hộp thư 2 cột: chọn ca bên trái để xem lịch sử và trả lời trực tiếp khách qua Messenger."
        right={
          <button className="btn" onClick={() => { reload(); if (selected) loadMessages(selected.id); }}>
            <RefreshCw size={15} />Làm mới
          </button>
        }
      />
      <Source live={live} loading={loading} />

      {feedback && (
        <div role="status" className={`mb-4 rounded-xl border px-3.5 py-2 text-xs font-medium ${feedback.ok ? 'border-primary/40 bg-primary/10' : 'border-danger/40 bg-danger/10 text-danger'}`}>
          {feedback.text}
        </div>
      )}

      {loading && (
        <div className="grid gap-4 lg:grid-cols-12">
          <div className="space-y-2 lg:col-span-4">
            <Skeleton className="h-20 w-full" />
            <Skeleton className="h-20 w-full" />
          </div>
          <Skeleton className="h-96 w-full lg:col-span-8" />
        </div>
      )}

      {!loading && !live && (
        <EmptyState
          title="Không tải được hàng chờ từ backend"
          description="Kiểm tra backend đang chạy và bạn đã đăng nhập đúng phiên."
        />
      )}

      {!loading && live && items.length === 0 && (
        <EmptyState
          title="Không có ca nào đang chờ nhân viên"
          description="Tất cả hội thoại hiện đang do AI xử lý hoặc đã hoàn tất."
        />
      )}

      {!loading && live && items.length > 0 && (
        <div className="grid gap-4 lg:grid-cols-12">
          {/* Cột trái: Danh sách ca */}
          <div className="space-y-2 lg:col-span-4">
            {items.map(h => {
              const w = mins(h.handoffAt);
              const late = w > SLA;
              const active = selected?.id === h.id;
              return (
                <button
                  key={h.id}
                  type="button"
                  onClick={() => { setSelectedId(h.id); setFeedback(null); revealOnSmallScreen(detailRef.current); }}
                  className={`card block w-full p-3.5 text-left transition-colors ${
                    active ? 'border-primary ring-1 ring-primary/40' : late ? 'border-danger/60' : 'hover:bg-surface-elevated'
                  }`}
                >
                  <div className="flex items-center gap-2">
                    <b className="text-sm">Khách …{h.senderId.slice(-4)}</b>
                    <span className={`ml-auto text-xs font-semibold ${late ? 'text-danger' : 'text-muted-fg'}`}>
                      {w}′ / {SLA}′
                    </span>
                  </div>
                  <div className="mt-1.5 flex items-center gap-2">
                    <Badge c={late ? 'red' : 'gray'}>{REASON[h.reason] ?? h.reason}</Badge>
                    <span className="ml-auto text-[11px] text-muted-fg">#{h.id}</span>
                  </div>
                </button>
              );
            })}
          </div>

          {/* Cột phải: Lịch sử & ô trả lời */}
          {selected && (
            <section ref={detailRef} className="card flex h-[75dvh] scroll-mt-20 flex-col overflow-hidden lg:col-span-8 lg:h-[540px]">
              <div className="flex flex-wrap items-center gap-2 border-b px-4 py-3">
                <div>
                  <div className="text-sm font-bold">Khách …{selected.senderId.slice(-4)} <span className="font-normal text-muted-fg">(#{selected.id})</span></div>
                  <div className="text-xs text-muted-fg">Lý do: {REASON[selected.reason] ?? selected.reason}</div>
                </div>
                <button className="btn ml-auto" onClick={() => setConfirmReturnId(selected.id)}>
                  <RotateCcw size={14} />Trả về cho AI
                </button>
              </div>

              <div className="flex-1 space-y-2.5 overflow-y-auto bg-bg/50 p-4">
                {msgLoading ? (
                  <div className="space-y-2">
                    <Skeleton className="h-10 w-2/3" />
                    <Skeleton className="ml-auto h-10 w-1/2" />
                  </div>
                ) : messages.length === 0 ? (
                  <p className="text-center text-xs text-muted-fg">Chưa có lịch sử tin nhắn.</p>
                ) : messages.map((m, idx) => {
                  const isOut = m.direction === 'OUT';
                  return (
                    <div key={idx} className={`flex flex-col ${isOut ? 'items-end' : 'items-start'}`}>
                      <div className={`max-w-[80%] whitespace-pre-wrap rounded-2xl px-3.5 py-2 text-sm ${
                        isOut ? 'bg-primary text-primary-fg' : 'border bg-card'
                      }`}>
                        {m.body}
                      </div>
                      <span className="mt-0.5 px-1 text-[10px] text-muted-fg">{isOut ? 'Hệ thống / Nhân viên' : 'Khách'} · {timeStr(m.sentAt)}</span>
                    </div>
                  );
                })}
              </div>

              <form onSubmit={sendReply} className="flex gap-2 border-t bg-card p-3">
                <input
                  value={replyText}
                  onChange={e => setReplyText(e.target.value)}
                  maxLength={1900}
                  placeholder="Nhập tin nhắn gửi khách qua Messenger…"
                  className="h-10 flex-1 rounded-lg border bg-bg px-3 text-sm outline-none focus:border-primary"
                />
                <button type="submit" disabled={sending || !replyText.trim()} className="btn btn-primary shrink-0">
                  <Send size={15} />{sending ? 'Đang gửi…' : 'Gửi'}
                </button>
              </form>
            </section>
          )}
        </div>
      )}

      <ConfirmModal
        open={confirmReturnId !== null}
        title="Trả hội thoại về cho AI?"
        message="Sau khi xác nhận, bot AI sẽ tiếp tục trả lời tự động các tin nhắn tiếp theo của khách."
        confirmLabel="Trả về AI"
        onConfirm={() => confirmReturnId !== null && returnToAi(confirmReturnId)}
        onCancel={() => setConfirmReturnId(null)}
      >
        <ReturnNoticeOption checked={notifyOnReturn} onChange={setNotifyOnReturn} />
      </ConfirmModal>
    </>
  );
}
