#!/usr/bin/env node
// Kiểm tra cấu hình triển khai (chỉ đọc, không bao giờ in giá trị bí mật).
// Dùng:
//   node scripts/predeploy-check.mjs [--env-file .env.deploy]
import fs from 'node:fs';

const args = process.argv.slice(2);
const envFileIdx = args.indexOf('--env-file');
const envFile = envFileIdx >= 0 ? args[envFileIdx + 1] : null;

let errors = 0;
const ok = (m) => console.log(`  ✓ ${m}`);
const warn = (m) => console.log(`  ! ${m}`);
const fail = (m) => { console.log(`  ✗ ${m}`); errors++; };

function loadEnv() {
  if (!envFile || !fs.existsSync(envFile)) {
    return { ...process.env };
  }
  const out = {};
  for (const line of fs.readFileSync(envFile, 'utf8').split(/\r?\n/)) {
    const t = line.trim();
    if (!t || t.startsWith('#')) continue;
    const i = t.indexOf('=');
    if (i <= 0) continue;
    out[t.slice(0, i).trim()] = t.slice(i + 1).trim().replace(/^["']|["']$/g, '');
  }
  return out;
}

const env = loadEnv();
const get = (k) => (env[k] ?? '').trim();
const isPlaceholder = (v) => /<[^>]+>|change-?me|example\.(com|org)/i.test(v);

console.log('\n── Biến bắt buộc Backend (Render) ──');
for (const k of ['POSTGRES_HOST', 'POSTGRES_DB', 'POSTGRES_USER', 'POSTGRES_PASSWORD', 'LLM_BASE_URL', 'LLM_API_KEY', 'FB_APP_SECRET', 'FB_VERIFY_TOKEN', 'FB_PAGE_ACCESS_TOKEN']) {
  const v = get(k);
  if (!v) fail(`${k} đang trống`);
  else if (isPlaceholder(v)) fail(`${k} còn chứa giá trị mẫu`);
  else ok(`${k} đã đặt`);
}

console.log('\n── Trả lời Messenger ──');
if (get('REPLY_WORKER_ENABLED').toLowerCase() === 'false') {
  fail('REPLY_WORKER_ENABLED=false: backend nhận tin nhưng bot sẽ KHÔNG trả lời khách trên Messenger');
} else {
  ok('Worker trả lời bật');
}
const idle = Number(get('REPLY_IDLE_POLL_MS') || '1000');
if (idle < 300000) warn(`REPLY_IDLE_POLL_MS=${idle}: worker quét DB thường xuyên, Neon miễn phí sẽ không ngủ (nên đặt 600000)`);
else ok(`REPLY_IDLE_POLL_MS=${idle}`);
if (get('POSTGRES_SSLMODE') === 'require') ok('POSTGRES_SSLMODE=require (Neon TLS)');
else warn('POSTGRES_SSLMODE chưa đặt là "require" (bắt buộc khi dùng Neon)');

console.log('\n── Biến bắt buộc Frontend (Vercel) ──');
const backendUrl = get('BACKEND_URL');
if (!backendUrl) fail('BACKEND_URL đang trống');
else if (!backendUrl.startsWith('https://')) fail('BACKEND_URL phải bắt đầu bằng https://');
else if (backendUrl.endsWith('/')) warn('BACKEND_URL không nên có dấu / ở cuối');
else if (/localhost|127\.0\.0\.1/.test(backendUrl)) fail('BACKEND_URL không được trỏ localhost trên production');
else ok(`BACKEND_URL hợp lệ (${new URL(backendUrl).origin})`);

const authSecret = get('AUTH_SECRET');
if (!authSecret) fail('AUTH_SECRET đang trống');
else if (authSecret.length < 32) warn(`AUTH_SECRET chỉ dài ${authSecret.length} ký tự (nên ≥ 32)`);
else ok('AUTH_SECRET đủ độ dài');

console.log('\n── Google OAuth (AUTH-01, tùy chọn) ──');
if (get('NEXT_PUBLIC_GOOGLE_AUTH_ENABLED') === 'true') {
  const webId = get('NEXT_PUBLIC_GOOGLE_CLIENT_ID');
  const apiId = get('GOOGLE_CLIENT_ID');
  if (!webId) fail('Đã bật NEXT_PUBLIC_GOOGLE_AUTH_ENABLED nhưng thiếu NEXT_PUBLIC_GOOGLE_CLIENT_ID');
  else ok('NEXT_PUBLIC_GOOGLE_CLIENT_ID đã đặt');
  if (!apiId) fail('Đã bật NEXT_PUBLIC_GOOGLE_AUTH_ENABLED nhưng thiếu GOOGLE_CLIENT_ID ở backend');
  else if (webId && apiId && webId !== apiId) fail('GOOGLE_CLIENT_ID (backend) khác NEXT_PUBLIC_GOOGLE_CLIENT_ID (frontend)');
  else ok('GOOGLE_CLIENT_ID khớp giữa backend và frontend');
} else {
  ok('Đăng nhập Google đang tắt (NEXT_PUBLIC_GOOGLE_AUTH_ENABLED != true)');
}

console.log(errors === 0 ? '\n✓ Pre-deploy check đạt.\n' : `\n✗ Có ${errors} lỗi chặn cần sửa trước khi deploy.\n`);
process.exit(errors === 0 ? 0 : 1);
