'use client';

import { useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { Eye, EyeOff, Loader2, Lock, ShieldCheck, Sprout, User, MessageSquareText } from 'lucide-react';
import { GoogleSignInButton } from '@/components/auth/google-button';

export default function Login() {
  const router = useRouter();
  const [mode, setMode] = useState<'in' | 'up'>('in');
  const [username, setU] = useState('');
  const [password, setP] = useState('');
  const [fullName, setN] = useState('');
  const [showPass, setShowPass] = useState(false);
  const [msg, setMsg] = useState<{ ok: boolean; t: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const [serverReady, setServerReady] = useState(false);
  const [waking, setWaking] = useState(true);

  useEffect(() => {
    let off = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    let attempts = 0;
    const maxAttempts = 20;

    async function ping() {
      attempts += 1;
      try {
        const r = await fetch('/api/health', { cache: 'no-store' });
        if (r.ok) {
          const j = (await r.json().catch(() => null)) as { status?: unknown } | null;
          if (j?.status === 'UP') {
            if (!off) {
              setServerReady(true);
              setWaking(false);
            }
            return;
          }
        }
      } catch {
        // Bỏ qua lỗi mạng tạm thời khi máy chủ đang thức dậy.
      }
      if (off) return;
      if (attempts >= maxAttempts) {
        setWaking(false);
        return;
      }
      timer = setTimeout(ping, 3000);
    }

    ping();
    return () => {
      off = true;
      if (timer) clearTimeout(timer);
    };
  }, []);

  const handleGoogleSuccess = useCallback(() => {
    router.replace('/');
  }, [router]);

  const handleGoogleError = useCallback((t: string) => {
    setMsg({ ok: false, t });
  }, []);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setMsg(null);
    try {
      const r = await fetch(mode === 'in' ? '/api/auth/login' : '/api/auth/register', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password, fullName }),
      });
      const j = await r.json().catch(() => ({}));
      if (!r.ok) {
        setMsg({ ok: false, t: j.error ?? j.message ?? `Không thực hiện được (mã ${r.status})` });
        return;
      }
      if (mode === 'in') {
        router.replace('/');
        return;
      }
      setMsg({ ok: true, t: j.message ?? 'Đã đăng ký. Chờ quản lý duyệt trước khi đăng nhập.' });
      setMode('in');
      setP('');
    } finally {
      setBusy(false);
    }
  }

  const input = 'h-11 w-full rounded-lg border bg-card px-3 text-sm outline-none transition-colors focus:border-primary';

  return (
    <main className="grid min-h-dvh place-items-center bg-bg p-4">
      <div className="grid w-full max-w-4xl overflow-hidden rounded-2xl border bg-card shadow-lg md:grid-cols-2">
        {/* Brand Panel (desktop) */}
        <section className="hidden flex-col justify-between bg-primary p-8 text-primary-fg md:flex">
          <div className="flex items-center gap-2.5 text-lg font-bold">
            <span className="grid size-9 place-items-center rounded-xl bg-white/20">
              <Sprout size={20} />
            </span>
            Phân Bón AI
          </div>
          <div className="space-y-4">
            <h2 className="text-2xl font-bold leading-snug">Trợ lý AI chăm sóc khách hàng qua Messenger</h2>
            <p className="text-sm opacity-90">
              Tự động tra cứu giá, tồn kho, đơn hàng và công nợ trong giới hạn an toàn. Luôn sẵn sàng chuyển nhân viên và ghi nhật ký kiểm soát.
            </p>
            <ul className="space-y-2 pt-2 text-xs opacity-95">
              <li className="flex items-center gap-2"><ShieldCheck size={15} />Phiên bảo mật bằng token do backend cấp</li>
              <li className="flex items-center gap-2"><MessageSquareText size={15} />Chuyển người &amp; trả lời trực tiếp Messenger</li>
            </ul>
          </div>
          <div className="text-[11px] opacity-80">Phân quyền hai tầng: Nhân viên &amp; Quản lý</div>
        </section>

        {/* Auth Form */}
        <section className="p-6 sm:p-8">
          <form onSubmit={submit} className="space-y-4">
            <div className="flex items-center gap-2 font-bold md:hidden">
              <span className="grid size-8 place-items-center rounded-lg bg-primary text-primary-fg">
                <Sprout size={18} />
              </span>
              Phân Bón AI
            </div>

            <div>
              <h1 className="text-xl font-bold tracking-tight">
                {mode === 'in' ? 'Đăng nhập hệ thống' : 'Đăng ký tài khoản'}
              </h1>
              <p className="mt-1 text-xs text-muted-fg">
                {mode === 'in'
                  ? 'Dành cho nhân viên và quản lý vận hành.'
                  : 'Tài khoản mới cần được quản lý duyệt trước khi đăng nhập.'}
              </p>
            </div>

            {waking && !serverReady && (
              <p
                role="status"
                className="flex items-center gap-2 rounded-lg border border-warn/40 bg-warn/10 px-3 py-2 text-xs text-muted-fg"
              >
                <Loader2 size={14} className="shrink-0 animate-spin text-warn" />
                Đang kết nối máy chủ...
              </p>
            )}

            {msg && (
              <p
                role="status"
                className={`rounded-lg border px-3 py-2 text-xs leading-relaxed ${
                  msg.ok ? 'border-primary/40 bg-primary/10 text-fg' : 'border-danger/40 bg-danger/10 text-danger'
                }`}
              >
                {msg.t}
              </p>
            )}

            {mode === 'up' && (
              <label className="block space-y-1 text-sm font-medium">
                <span>Họ tên</span>
                <input className={input} value={fullName} onChange={e => setN(e.target.value)} maxLength={80} required placeholder="Nguyễn Văn A" />
              </label>
            )}

            <label className="block space-y-1 text-sm font-medium">
              <span>Tên đăng nhập</span>
              <div className="relative">
                <User size={16} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted-fg" />
                <input
                  className={`${input} pl-9`}
                  value={username}
                  onChange={e => setU(e.target.value)}
                  autoComplete="username"
                  maxLength={30}
                  required
                  placeholder="Nhập tên đăng nhập"
                />
              </div>
            </label>

            <label className="block space-y-1 text-sm font-medium">
              <span>Mật khẩu</span>
              <div className="relative">
                <Lock size={16} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-muted-fg" />
                <input
                  className={`${input} pl-9 pr-10`}
                  type={showPass ? 'text' : 'password'}
                  value={password}
                  onChange={e => setP(e.target.value)}
                  autoComplete={mode === 'in' ? 'current-password' : 'new-password'}
                  maxLength={72}
                  required
                  placeholder="Nhập mật khẩu"
                />
                <button
                  type="button"
                  aria-label={showPass ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  onClick={() => setShowPass(v => !v)}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 text-muted-fg hover:text-fg"
                >
                  {showPass ? <EyeOff size={16} /> : <Eye size={16} />}
                </button>
              </div>
            </label>

            {mode === 'up' && (
              <p className="text-xs text-muted-fg">
                Tên 3–30 ký tự (chữ, số, . _ -). Mật khẩu từ 10 ký tự, có cả chữ và số.
              </p>
            )}

            <button disabled={busy} className="btn btn-primary h-11 w-full">
              {busy ? 'Đang xử lý…' : mode === 'in' ? 'Đăng nhập' : 'Gửi yêu cầu đăng ký'}
            </button>

            {mode === 'in' && (
              <GoogleSignInButton onSuccess={handleGoogleSuccess} onError={handleGoogleError} />
            )}

            <button
              type="button"
              onClick={() => { setMode(mode === 'in' ? 'up' : 'in'); setMsg(null); }}
              className="w-full pt-1 text-center text-xs text-muted-fg underline underline-offset-2 hover:text-fg"
            >
              {mode === 'in' ? 'Chưa có tài khoản? Đăng ký' : 'Đã có tài khoản? Đăng nhập'}
            </button>
          </form>
        </section>
      </div>
    </main>
  );
}
