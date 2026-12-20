import { cookieHeader, readSession } from '@/lib/session';

export async function POST(req: Request) {
  const base = process.env.BACKEND_URL?.replace(/\/$/, '');
  const s = readSession(req);
  if (base && s?.token) {
    try {
      await fetch(`${base}/api/auth/logout`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${s.token}` },
        cache: 'no-store',
        signal: AbortSignal.timeout(5000),
      });
    } catch {
      // Vẫn xóa cookie phía trình duyệt dù backend tạm thời không phản hồi.
    }
  }
  return new Response(JSON.stringify({ ok: true }), {
    status: 200,
    headers: { 'content-type': 'application/json', 'set-cookie': cookieHeader('', 0) },
  });
}
