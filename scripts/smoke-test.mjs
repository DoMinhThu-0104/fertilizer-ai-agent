#!/usr/bin/env node
// Smoke test sau khi deploy (chỉ đọc, an toàn chạy trên production).
// Dùng:
//   node scripts/smoke-test.mjs https://<backend>.onrender.com https://<frontend>.vercel.app
const [backendArg, frontendArg] = process.argv.slice(2);
const backend = (backendArg ?? '').replace(/\/$/, '');
const frontend = (frontendArg ?? '').replace(/\/$/, '');

if (!/^https?:\/\//.test(backend)) {
  console.error('Cách dùng: node scripts/smoke-test.mjs <backend-url> [frontend-url]');
  process.exit(2);
}

let failed = 0;
const assert = (cond, msg) => { if (!cond) throw new Error(msg); };
async function check(name, fn) {
  const t = Date.now();
  try {
    const detail = await fn();
    console.log(`  ✓ ${name} (${Date.now() - t} ms)${detail ? ' — ' + detail : ''}`);
  } catch (e) {
    failed++;
    console.log(`  ✗ ${name} (${Date.now() - t} ms) — ${e?.message ?? e}`);
  }
}

console.log(`\n── Kiểm tra Backend: ${backend} ──`);
await check('GET /api/health/live', async () => {
  const r = await fetch(`${backend}/api/health/live`, { signal: AbortSignal.timeout(30000) });
  assert(r.status === 200, `HTTP ${r.status}`);
  const j = await r.json();
  assert(j?.status === 'UP', `body=${JSON.stringify(j)}`);
});
await check('GET /api/health', async () => {
  const r = await fetch(`${backend}/api/health`, { signal: AbortSignal.timeout(15000) });
  assert(r.status === 200, `HTTP ${r.status}`);
});
for (const p of ['/api/orders', '/api/products', '/api/handoffs', '/api/audit', '/api/auth/me']) {
  await check(`Chặn 401 khi chưa đăng nhập: ${p}`, async () => {
    const r = await fetch(`${backend}${p}`, { redirect: 'manual', signal: AbortSignal.timeout(10000) });
    assert(r.status === 401, `HTTP ${r.status}`);
  });
}

if (/^https?:\/\//.test(frontend)) {
  console.log(`\n── Kiểm tra Frontend: ${frontend} ──`);
  await check('GET /login', async () => {
    const r = await fetch(`${frontend}/login`, { signal: AbortSignal.timeout(15000) });
    assert(r.status === 200, `HTTP ${r.status}`);
  });
  await check('Security headers', async () => {
    const r = await fetch(`${frontend}/login`, { signal: AbortSignal.timeout(15000) });
    const required = ['x-content-type-options', 'x-frame-options', 'referrer-policy', 'permissions-policy'];
    const missing = required.filter((h) => !r.headers.get(h));
    if (frontend.startsWith('https://') && !r.headers.get('strict-transport-security')) {
      missing.push('strict-transport-security');
    }
    assert(missing.length === 0, `thiếu: ${missing.join(', ')}`);
    assert(!r.headers.get('x-powered-by'), 'x-powered-by bị lộ');
  });
  await check('Proxy chặn 401 khi chưa đăng nhập', async () => {
    const r = await fetch(`${frontend}/api/backend/orders`, { redirect: 'manual', signal: AbortSignal.timeout(10000) });
    assert(r.status === 401, `HTTP ${r.status}`);
  });
}

console.log(failed === 0 ? '\n✓ Smoke test đạt toàn bộ.\n' : `\n✗ Smoke test có ${failed} mục lỗi.\n`);
process.exit(failed === 0 ? 0 : 1);
