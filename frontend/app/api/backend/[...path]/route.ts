// Proxy phía máy chủ: thông tin đăng nhập backend không bao giờ xuống trình duyệt.
// Chỉ cho phép các đường dẫn đã liệt kê; mọi thứ khác bị từ chối.
const ALLOW: { m: string; re: RegExp }[] = [
  { m: 'POST', re: /^chat$/ },
  { m: 'GET', re: /^handoffs$/ },
  { m: 'GET', re: /^conversations\/\d+\/messages$/ },
  { m: 'POST', re: /^handoffs\/\d+\/return-to-ai$/ },
  { m: 'GET', re: /^audit$/ },
  { m: 'GET', re: /^approvals$/ },
  { m: 'POST', re: /^approvals\/\d+\/decide$/ },
  { m: 'POST', re: /^customers\/\d+\/link-code$/ },
];

export const maxDuration = 60;

async function handle(req: Request, ctx: { params: Promise<{ path: string[] }> }) {
  const base = process.env.BACKEND_URL;
  if (!base) return Response.json({ error: 'BACKEND_URL chưa cấu hình' }, { status: 503 });
  const path = (await ctx.params).path.join('/');
  if (!ALLOW.some(a => a.m === req.method && a.re.test(path))) return Response.json({ error: 'không cho phép' }, { status: 403 });
  const url = new URL(req.url);
  const auth = Buffer.from(`${process.env.BACKEND_USER ?? 'admin'}:${process.env.BACKEND_PASSWORD ?? ''}`).toString('base64');
  try {
    const r = await fetch(`${base.replace(/\/$/, '')}/api/${path}${url.search}`, {
      method: req.method, headers: { Authorization: `Basic ${auth}`, ...(req.method === 'POST' ? { 'Content-Type': 'application/json' } : {}) }, body: req.method === 'POST' ? (await req.text()) || undefined : undefined, cache: 'no-store', signal: AbortSignal.timeout(path === 'chat' ? 55000 : 8000),
    });
    return new Response(await r.text(), { status: r.status, headers: { 'content-type': r.headers.get('content-type') ?? 'application/json' } });
  } catch {
    return Response.json({ error: 'không kết nối được backend' }, { status: 502 });
  }
}
export { handle as GET, handle as POST };
