import { TTL_SECONDS, cookieHeader, sameOrigin, seal } from '@/lib/session';

const MSG = 'Sai tên đăng nhập hoặc mật khẩu, hoặc tài khoản chưa được quản lý duyệt.';
const RATE_LIMIT_MSG = 'Quá nhiều lần đăng nhập thất bại. Vui lòng thử lại sau ít phút.';
const MAX_FAILED_ATTEMPTS = 10;
const WINDOW_MS = 10 * 60 * 1000;

type FailureRecord = { count: number; resetAt: number };
const failedLogins = new Map<string, FailureRecord>();

function clientIp(req: Request): string {
  const forwarded = req.headers.get('x-forwarded-for');
  const first = forwarded?.split(',')[0]?.trim();
  return first || 'local';
}

function pruneExpired(now: number): void {
  for (const [ip, record] of failedLogins) {
    if (record.resetAt <= now) {
      failedLogins.delete(ip);
    }
  }
}

function retryAfterSeconds(ip: string, now: number): number | null {
  pruneExpired(now);
  const record = failedLogins.get(ip);
  if (!record || record.count < MAX_FAILED_ATTEMPTS) return null;
  return Math.max(1, Math.ceil((record.resetAt - now) / 1000));
}

function recordFailure(ip: string, now: number): void {
  pruneExpired(now);
  const record = failedLogins.get(ip);
  if (!record) {
    failedLogins.set(ip, { count: 1, resetAt: now + WINDOW_MS });
  } else {
    record.count += 1;
  }
}

export async function POST(req: Request) {
  const base = process.env.BACKEND_URL?.replace(/\/$/, '');
  if (!base) return Response.json({ error: 'BACKEND_URL chưa cấu hình' }, { status: 503 });
  if (!sameOrigin(req)) return Response.json({ error: 'không cho phép' }, { status: 403 });
  const ip = clientIp(req);
  const retryAfter = retryAfterSeconds(ip, Date.now());
  if (retryAfter !== null) {
    return Response.json(
      { error: RATE_LIMIT_MSG },
      { status: 429, headers: { 'retry-after': String(retryAfter) } },
    );
  }
  let b: { username?: string; password?: string };
  try { b = await req.json(); } catch { return Response.json({ error: 'dữ liệu không hợp lệ' }, { status: 400 }); }
  const username = String(b.username ?? '').trim();
  const password = String(b.password ?? '');
  if (!username || !password || username.length > 30 || password.length > 72) {
    recordFailure(ip, Date.now());
    return Response.json({ error: MSG }, { status: 401 });
  }
  try {
    // Gọi API đăng nhập để backend tính khóa tài khoản và ghi nhật ký LOGIN / LOGIN_FAILED.
    const r = await fetch(`${base}/api/auth/login`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ username, password }), cache: 'no-store', signal: AbortSignal.timeout(8000) });
    if (!r.ok) {
      if (r.status >= 500) {
        return Response.json(
          { error: 'Máy chủ đang khởi động hoặc tạm gián đoạn, vui lòng thử lại sau ít giây.' },
          { status: 502 },
        );
      }
      recordFailure(ip, Date.now());
      let m = MSG;
      try { const j = await r.json(); if (r.status === 423 && j?.message) m = String(j.message); } catch {}
      return Response.json({ error: m }, { status: r.status === 423 ? 423 : 401 });
    }
    const info = (await r.json()) as { username?: string; roles?: string[]; token?: string; expiresAt?: string };
    if (!info.token || !info.username) {
      recordFailure(ip, Date.now());
      return Response.json({ error: 'Backend chưa trả token phiên đăng nhập.' }, { status: 502 });
    }
    failedLogins.delete(ip);
    const exp = info.expiresAt ? Date.parse(info.expiresAt) : Date.now() + TTL_SECONDS * 1000;
    const maxAge = Math.max(60, Math.min(TTL_SECONDS, Math.floor((exp - Date.now()) / 1000)));
    const roles = Array.isArray(info.roles) ? info.roles : [];
    const value = seal({ u: info.username, token: info.token, roles, exp });
    return new Response(
      JSON.stringify({ username: info.username, roles }),
      { status: 200, headers: { 'content-type': 'application/json', 'set-cookie': cookieHeader(value, maxAge) } },
    );
  } catch {
    return Response.json({ error: 'không kết nối được backend' }, { status: 502 });
  }
}
