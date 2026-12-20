/** Proxy kiểm tra trạng thái sống của backend để đánh thức máy chủ (không lộ URL hay thông tin nội bộ). */
export async function GET() {
  const base = process.env.BACKEND_URL?.replace(/\/$/, '');
  if (!base) {
    return Response.json({ status: 'DOWN' }, { status: 503 });
  }
  try {
    const r = await fetch(`${base}/api/health`, {
      cache: 'no-store',
      signal: AbortSignal.timeout(8000),
    });
    if (!r.ok) {
      return Response.json({ status: 'DOWN' }, { status: 503 });
    }
    const data = (await r.json().catch(() => null)) as { status?: unknown } | null;
    if (data?.status === 'UP') {
      return Response.json({ status: 'UP' }, { status: 200 });
    }
    return Response.json({ status: 'DOWN' }, { status: 503 });
  } catch {
    return Response.json({ status: 'DOWN' }, { status: 503 });
  }
}
