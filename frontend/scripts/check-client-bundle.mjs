#!/usr/bin/env node
// Quét bundle phía trình duyệt (.next/static) để đảm bảo không có giá trị bí mật lọt ra client.
// Chạy sau `npm run build` với các biến canary trong CI.
import fs from 'node:fs';
import path from 'node:path';

const SECRET_KEYS = ['AUTH_SECRET', 'BACKEND_URL', 'LLM_API_KEY', 'FB_APP_SECRET', 'FB_PAGE_ACCESS_TOKEN'];
const staticDir = path.join(process.cwd(), '.next', 'static');

if (!fs.existsSync(staticDir)) {
  console.error('Không tìm thấy .next/static — hãy chạy npm run build trước.');
  process.exit(2);
}

const needles = SECRET_KEYS
  .map((k) => [k, (process.env[k] ?? '').trim()])
  .filter(([, v]) => v.length >= 10);

if (needles.length === 0) {
  console.log('Không có biến bí mật nào đủ dài (≥10 ký tự) trong môi trường hiện tại để quét.');
  process.exit(0);
}

function walk(dir) {
  const out = [];
  for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, ent.name);
    if (ent.isDirectory()) out.push(...walk(p));
    else if (/\.(js|mjs|css|json|txt)$/i.test(ent.name)) out.push(p);
  }
  return out;
}

const leaks = [];
for (const file of walk(staticDir)) {
  const content = fs.readFileSync(file, 'utf8');
  for (const [k, v] of needles) {
    if (content.includes(v)) {
      leaks.push(`${k} trong ${path.relative(process.cwd(), file)}`);
    }
  }
}

if (leaks.length > 0) {
  console.error('✗ Phát hiện biến bí mật lọt ra client bundle:');
  for (const l of leaks) console.error('  - ' + l);
  process.exit(1);
}
console.log(`✓ Đã quét ${walk(staticDir).length} tệp static — không lộ ${needles.length} biến bí mật.`);
