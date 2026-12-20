import { TTL_SECONDS, cookieHeader, sameOrigin, seal } from '@/lib/session';

export async function POST(req: Request) {
  const base = process.env.BACKEND_URL?.replace(/\/$/, '');
  if (!base) return Response.json({ error: 'BACKEND_URL chưa cấu hình' }, { status: 503 });
  if (!sameOrigin(req)) return Response.json({ error: 'không cho phép' }, { status: 403 });

  let b: { idToken?: string };
  try { b = await req.json(); } catch { return Response.json({ error: 'dữ liệu không hợp lệ' }, { status: 400 }); }
  const idToken = String(b.idToken ?? '').trim();
  if (!idToken || idToken.length > 4096) {
    return Response.json({ error: 'Thiếu mã xác thực Google.' }, { status: 400 });
  }

  try {
    const r = await fetch(`${base}/api/auth/google`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ idToken }),
      cache: 'no-store',
      signal: AbortSignal.timeout(10000),
    });
    const j = (await r.json().catch(() => ({}))) as {
      username?: string; roles?: string[]; token?: string; expiresAt?: string; error?: string; status?: string;
    };
    if (!r.ok) {
      return Response.json({ error: j.error ?? 'Đăng nhập Google không thành công.', status: j.status }, { status: r.status });
    }
    if (!j.token || !j.username) {
      return Response.json({ error: 'Backend chưa trả token phiên đăng nhập.' }, { status: 502 });
    }
    const exp = j.expiresAt ? Date.parse(j.expiresAt) : Date.now() + TTL_SECONDS * 1000;
    const maxAge = Math.max(60, Math.min(TTL_SECONDS, Math.floor((exp - Date.now()) / 1000)));
    const roles = Array.isArray(j.roles) ? j.roles : [];
    const value = seal({ u: j.username, token: j.token, roles, exp });
    return new Response(
      JSON.stringify({ username: j.username, roles }),
      { status: 200, headers: { 'content-type': 'application/json', 'set-cookie': cookieHeader(value, maxAge) } },
    );
  } catch {
    return Response.json({ error: 'không kết nối được backend' }, { status: 502 });
  }
}
