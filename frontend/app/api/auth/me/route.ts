import { readSession } from '@/lib/session';

export async function GET(req: Request) {
  const s = readSession(req);
  if (!s) return Response.json({ error: 'chưa đăng nhập' }, { status: 401, headers: { 'cache-control': 'no-store' } });
  return Response.json({ username: s.u, roles: s.roles }, { headers: { 'cache-control': 'no-store' } });
}
