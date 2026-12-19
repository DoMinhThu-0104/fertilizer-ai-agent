'use client';
import { useState } from 'react';
import { useRouter } from 'next/navigation';
import { Sprout } from 'lucide-react';

export default function Login() {
  const router = useRouter();
  const [mode, setMode] = useState<'in' | 'up'>('in');
  const [username, setU] = useState('');
  const [password, setP] = useState('');
  const [fullName, setN] = useState('');
  const [msg, setMsg] = useState<{ ok: boolean; t: string } | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true); setMsg(null);
    try {
      const r = await fetch(mode === 'in' ? '/api/auth/login' : '/api/auth/register', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username, password, fullName }) });
      const j = await r.json().catch(() => ({}));
      if (!r.ok) { setMsg({ ok: false, t: j.error ?? j.message ?? 'Không thực hiện được (mã ' + r.status + ')' }); return; }
      if (mode === 'in') { router.replace('/'); return; }
      setMsg({ ok: true, t: j.message ?? 'Đã đăng ký. Chờ quản lý duyệt trước khi đăng nhập.' });
      setMode('in'); setP('');
    } finally { setBusy(false); }
  }
  const input = 'w-full rounded-lg border bg-card px-3 py-2 text-sm';
  return (
    <main className="grid min-h-dvh place-items-center p-4">
      <form onSubmit={submit} className="card w-full max-w-sm space-y-3 p-6">
        <div className="flex items-center gap-2 font-bold"><span className="grid size-8 place-items-center rounded-lg bg-primary text-primary-fg"><Sprout size={18} /></span>Phân Bón AI</div>
        <h1 className="text-lg font-semibold">{mode === 'in' ? 'Đăng nhập' : 'Đăng ký tài khoản'}</h1>
        {msg && <p role="status" className={`rounded-lg border px-3 py-2 text-xs ${msg.ok ? 'border-primary/40 bg-primary/10' : 'border-danger/40 bg-danger/10'}`}>{msg.t}</p>}
        {mode === 'up' && <label className="block text-sm">Họ tên<input className={input} value={fullName} onChange={e => setN(e.target.value)} maxLength={80} required /></label>}
        <label className="block text-sm">Tên đăng nhập<input className={input} value={username} onChange={e => setU(e.target.value)} autoComplete="username" maxLength={30} required /></label>
        <label className="block text-sm">Mật khẩu<input className={input} type="password" value={password} onChange={e => setP(e.target.value)} autoComplete={mode === 'in' ? 'current-password' : 'new-password'} maxLength={72} required /></label>
        {mode === 'up' && <p className="text-xs text-muted-fg">Tên 3–30 ký tự (chữ, số, . _ -). Mật khẩu từ 10 ký tự, có cả chữ và số. Tài khoản mới cần quản lý duyệt.</p>}
        <button disabled={busy} className="w-full rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-fg disabled:opacity-60">{busy ? 'Đang xử lý…' : mode === 'in' ? 'Đăng nhập' : 'Đăng ký'}</button>
        <button type="button" onClick={() => { setMode(mode === 'in' ? 'up' : 'in'); setMsg(null); }} className="w-full text-center text-sm text-muted-fg underline">{mode === 'in' ? 'Chưa có tài khoản? Đăng ký' : 'Đã có tài khoản? Đăng nhập'}</button>
      </form>
    </main>);
}
