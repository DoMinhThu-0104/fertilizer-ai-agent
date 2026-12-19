import { sameOrigin } from '@/lib/session';

export async function POST(req: Request) {
  const base = process.env.BACKEND_URL?.replace(/\/$/, '');
  if (!base) return Response.json({ error: 'BACKEND_URL chưa cấu hình' }, { status: 503 });
  if (!sameOrigin(req)) return Response.json({ error: 'không cho phép' }, { status: 403 });
  let b: Record<string, unknown>;
  try { b = await req.json(); } catch { return Response.json({ error: 'dữ liệu không hợp lệ' }, { status: 400 }); }
  const body = { username: String(b.username ?? ''), password: String(b.password ?? ''), fullName: String(b.fullName ?? '') };
  try {
    const r = await fetch(`${base}/api/auth/register`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body), cache: 'no-store', signal: AbortSignal.timeout(8000) });
    return new Response(await r.text(), { status: r.status, headers: { 'content-type': r.headers.get('content-type') ?? 'application/json' } });
  } catch {
    return Response.json({ error: 'không kết nối được backend' }, { status: 502 });
  }
}
