// Proxy phía máy chủ: dùng Bearer token của CHÍNH người đang đăng nhập (cookie mã hóa AES-GCM), không giữ mật khẩu (SEC-04).
// Chỉ cho phép các đường dẫn đã liệt kê; mục manager chỉ vai MANAGER được gọi (backend cũng kiểm tra lại).
import { isManager, readSession, sameOrigin } from '@/lib/session';

const ALLOW: { m: string; re: RegExp; manager?: boolean }[] = [
  { m: 'POST', re: /^chat$/ },
  { m: 'GET', re: /^stats$/ },
  { m: 'GET', re: /^knowledge$/ },
  { m: 'POST', re: /^knowledge$/, manager: true },
  { m: 'POST', re: /^knowledge\/\d+\/(update|delete)$/, manager: true },
  { m: 'GET', re: /^bot-settings$/ },
  { m: 'POST', re: /^bot-settings$/, manager: true },
  { m: 'GET', re: /^handoffs$/ },
  { m: 'GET', re: /^conversations$/ },
  { m: 'GET', re: /^conversations\/\d+\/(messages|need)$/ },
  { m: 'POST', re: /^conversations\/\d+\/(takeover|retry)$/ },
  { m: 'POST', re: /^handoffs\/\d+\/reply$/ },
  { m: 'POST', re: /^handoffs\/\d+\/return-to-ai$/ },
  { m: 'GET', re: /^audit$/, manager: true },
  { m: 'GET', re: /^approvals$/, manager: true },
  { m: 'POST', re: /^approvals\/\d+\/decide$/, manager: true },
  { m: 'POST', re: /^customers\/\d+\/link-code$/ },
  { m: 'GET', re: /^auth\/pending$/, manager: true },
  { m: 'POST', re: /^auth\/users\/\d+\/(approve|reject)$/, manager: true },
  { m: 'GET', re: /^products$/ },
  { m: 'POST', re: /^products$/, manager: true },
  { m: 'POST', re: /^products\/\d+\/update$/, manager: true },
  { m: 'GET', re: /^customers$/ },
  { m: 'GET', re: /^portal\/customers$/ },
  { m: 'GET', re: /^portal\/customers\/\d+$/ },
  { m: 'POST', re: /^customers$/ },
  { m: 'POST', re: /^customers\/\d+\/update$/, manager: true },
  { m: 'GET', re: /^orders$/ },
  { m: 'GET', re: /^orders\/\d+\/lines$/ },
  { m: 'POST', re: /^orders$/ },
  { m: 'POST', re: /^orders\/\d+\/status$/ },
];

export const maxDuration = 60;

async function handle(req: Request, ctx: { params: Promise<{ path: string[] }> }) {
  const base = process.env.BACKEND_URL;
  if (!base) return Response.json({ error: 'BACKEND_URL chưa cấu hình' }, { status: 503 });
  const s = readSession(req);
  if (!s) return Response.json({ error: 'chưa đăng nhập' }, { status: 401 });
  const path = (await ctx.params).path.join('/');
  const rule = ALLOW.find(a => a.m === req.method && a.re.test(path));
  if (!rule) return Response.json({ error: 'không cho phép' }, { status: 403 });
  if (rule.manager && !isManager(s.roles)) return Response.json({ error: 'cần vai MANAGER' }, { status: 403 });
  if (req.method === 'POST' && !sameOrigin(req)) return Response.json({ error: 'không cho phép' }, { status: 403 });
  const url = new URL(req.url);
  try {
    const r = await fetch(`${base.replace(/\/$/, '')}/api/${path}${url.search}`, {
      method: req.method,
      headers: { Authorization: `Bearer ${s.token}`, ...(req.method === 'POST' ? { 'Content-Type': 'application/json' } : {}) },
      body: req.method === 'POST' ? (await req.text()) || undefined : undefined,
      cache: 'no-store',
      signal: AbortSignal.timeout(path === 'chat' ? 55000 : 8000),
    });
    return new Response(await r.text(), { status: r.status, headers: { 'content-type': r.headers.get('content-type') ?? 'application/json' } });
  } catch {
    return Response.json({ error: 'không kết nối được backend' }, { status: 502 });
  }
}
export { handle as GET, handle as POST };
