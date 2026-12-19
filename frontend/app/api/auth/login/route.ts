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
      recordFailure(ip, Date.now());
      let m = MSG;
      try { const j = await r.json(); if (r.status === 423 && j?.message) m = String(j.message); } catch {}
      return Response.json({ error: m }, { status: r.status === 423 ? 423 : 401 });
    }
    let name = username.toLowerCase();
    try { const j = await r.json(); if (typeof j?.username === 'string') name = j.username; } catch {}
    const auth = Buffer.from(`${name}:${password}`).toString('base64');
    const me = await fetch(`${base}/api/auth/me`, { headers: { Authorization: `Basic ${auth}` }, cache: 'no-store', signal: AbortSignal.timeout(8000) });
    if (!me.ok) {
      recordFailure(ip, Date.now());
      return Response.json({ error: MSG }, { status: 401 });
    }
    failedLogins.delete(ip);
    const info = (await me.json()) as { username: string; roles: string[] };
    const value = seal({ u: info.username, p: password, roles: info.roles ?? [], exp: Date.now() + TTL_SECONDS * 1000 });
    return new Response(JSON.stringify({ username: info.username, roles: info.roles ?? [] }), { status: 200, headers: { 'content-type': 'application/json', 'set-cookie': cookieHeader(value, TTL_SECONDS) } });
  } catch {
    return Response.json({ error: 'không kết nối được backend' }, { status: 502 });
  }
}
