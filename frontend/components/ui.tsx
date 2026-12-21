import clsx from 'clsx';

export function Title({ t, s, right }: { t: string; s?: string; right?: React.ReactNode }) {
  return (
    <div className="mb-5 flex flex-wrap items-end justify-between gap-3">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">{t}</h1>
        {s && <p className="mt-1 max-w-2xl text-sm text-muted-fg">{s}</p>}
      </div>
      {right}
    </div>
  );
}

export function Pain({ children, basis, evidence }: { children: React.ReactNode; basis: 'survey' | 'hypothesis'; evidence?: string }) {
  return (
    <div className="mb-5 rounded-xl border border-warn/35 bg-warn/10 px-3.5 py-2.5 text-sm">
      <b className="text-warn">Nỗi đau giải quyết:</b> {children}
      <div className="mt-1 text-xs text-muted-fg">
        {basis === 'survey'
          ? <><b>Căn cứ khảo sát 25 kênh (thăm dò, mẫu nhỏ):</b> {evidence}</>
          : <><b>Giả thuyết thiết kế, chưa kiểm chứng với người dùng thật.</b> {evidence}</>}
      </div>
    </div>
  );
}

const MOCK_NOTE = (
  <>
    <b>Dữ liệu thật:</b> Tổng quan, Hội thoại Messenger, Sản phẩm, Khách hàng, Đơn hàng, Chuyển người (gửi trả lời Messenger), Chờ duyệt, Nhật ký, Tài khoản, Tri thức và Giới hạn bot (khi có BACKEND_URL).{' '}
    <b>Còn là dữ liệu mẫu:</b> Marketing; số liệu ở trang này không phải kết quả đo. Cổng khách dùng dữ liệu thật ở chế độ nhân viên xem thử.
  </>
);

/** Trên điện thoại thu gọn thành một dòng bấm để mở, để không chiếm chỗ đầu mỗi trang. */
export function MockBanner() {
  return (
    <div role="note" className="mb-4 rounded-xl border border-info/35 bg-info/10 px-3.5 py-2 text-xs leading-relaxed">
      <details className="md:hidden">
        <summary className="cursor-pointer select-none font-semibold">Nguồn dữ liệu: dữ liệu thật, trừ trang Marketing</summary>
        <div className="mt-1.5">{MOCK_NOTE}</div>
      </details>
      <div className="hidden md:block">{MOCK_NOTE}</div>
    </div>
  );
}

const tone = {
  green: 'bg-primary/15 text-primary',
  red: 'bg-danger/15 text-danger',
  amber: 'bg-warn/15 text-warn',
  blue: 'bg-info/15 text-info',
  gray: 'bg-muted text-muted-fg',
};

export function Badge({ c = 'gray', children }: { c?: keyof typeof tone; children: React.ReactNode }) {
  return <span className={clsx('badge', tone[c])}>{children}</span>;
}

export function Skeleton({ className }: { className?: string }) {
  return <div aria-hidden="true" className={clsx('skeleton', className)} />;
}

export function EmptyState({ title, description, action }: { title: string; description?: string; action?: React.ReactNode }) {
  return (
    <div className="card flex flex-col items-center justify-center px-6 py-10 text-center">
      <p className="text-sm font-semibold">{title}</p>
      {description && <p className="mt-1 max-w-md text-xs text-muted-fg">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

export function ConfirmModal({
  open,
  title,
  message,
  confirmLabel = 'Xác nhận',
  cancelLabel = 'Hủy',
  danger = false,
  busy = false,
  onConfirm,
  onCancel,
  children,
}: {
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  danger?: boolean;
  busy?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
  children?: React.ReactNode;
}) {
  if (!open) return null;
  return (
    <div role="dialog" aria-modal="true" className="fixed inset-0 z-50 grid place-items-center bg-black/50 p-4 backdrop-blur-[2px]">
      <div className="card w-full max-w-sm space-y-4 p-5 shadow-xl">
        <div>
          <h2 className="text-base font-bold">{title}</h2>
          <p className="mt-1.5 text-sm text-muted-fg">{message}</p>
        </div>
        {children}
        <div className="flex justify-end gap-2">
          <button type="button" className="btn" disabled={busy} onClick={onCancel}>{cancelLabel}</button>
          <button type="button" className={clsx('btn', danger ? 'btn-danger' : 'btn-primary')} disabled={busy} onClick={onConfirm}>
            {busy ? 'Đang xử lý…' : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}

/** Giống HandoffService.BACK_TO_AI_NOTICE ở backend: câu nhắn khách khi trả hội thoại về bot. */
export const BACK_TO_AI_NOTICE =
  'Trợ lý AI của đại lý sẽ tiếp tục hỗ trợ anh/chị. Khi cần gặp nhân viên, anh/chị cứ nhắn "gặp nhân viên" nhé.';

/** Ô chọn trong hộp xác nhận "Trả về AI": có nhắn khách câu báo bot tiếp tục hỗ trợ hay không. */
export function ReturnNoticeOption({ checked, onChange }: { checked: boolean; onChange: (v: boolean) => void }) {
  return (
    <label className="flex cursor-pointer items-start gap-2 rounded-lg border bg-muted/40 p-3 text-sm">
      <input type="checkbox" className="mt-0.5" checked={checked} onChange={e => onChange(e.target.checked)} />
      <span>
        <span className="font-medium">Nhắn khách biết bot tiếp tục hỗ trợ</span>
        <span className="mt-1 block text-xs text-muted-fg">&ldquo;{BACK_TO_AI_NOTICE}&rdquo;</span>
      </span>
    </label>
  );
}

/** Câu bổ sung vào thông báo sau khi trả về AI, theo việc có nhắn khách được hay không. */
export function returnNote(asked: boolean, sent: boolean) {
  if (!asked) return '';
  return sent ? ' Đã nhắn khách.' : ' Chưa nhắn được khách (có thể ngoài cửa sổ 24 giờ của Meta).';
}
