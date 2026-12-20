// Phiên đăng nhập của web: token do backend cấp được mã hóa AES-256-GCM trong cookie httpOnly.
// Không còn lưu mật khẩu người dùng trong cookie (SEC-04).
// Cần biến môi trường AUTH_SECRET (từ 16 ký tự, nên >= 32 ký tự, giữ ngoài Git).
import { createCipheriv, createDecipheriv, createHash, randomBytes } from 'node:crypto';

export const COOKIE = 'fb_session';
export const TTL_SECONDS = 8 * 3600;
export type Session = { u: string; token: string; roles: string[]; exp: number };

function key() {
  const s = process.env.AUTH_SECRET;
  if (!s || s.length < 16) throw new Error('AUTH_SECRET chưa cấu hình (ít nhất 16 ký tự)');
  return createHash('sha256').update(s).digest();
}

export function seal(s: Session): string {
  const iv = randomBytes(12);
  const c = createCipheriv('aes-256-gcm', key(), iv);
  const enc = Buffer.concat([c.update(JSON.stringify(s), 'utf8'), c.final()]);
  return Buffer.concat([iv, c.getAuthTag(), enc]).toString('base64url');
}

export function readSession(req: Request): Session | null {
  try {
    const m = /(?:^|;\s*)fb_session=([^;]+)/.exec(req.headers.get('cookie') ?? '');
    if (!m) return null;
    const b = Buffer.from(m[1], 'base64url');
    const d = createDecipheriv('aes-256-gcm', key(), b.subarray(0, 12));
    d.setAuthTag(b.subarray(12, 28));
    const s = JSON.parse(Buffer.concat([d.update(b.subarray(28)), d.final()]).toString('utf8')) as Partial<Session>;
    if (!s.u || !s.token || typeof s.exp !== 'number') return null;
    return s.exp > Date.now() ? { u: s.u, token: s.token, roles: Array.isArray(s.roles) ? s.roles : [], exp: s.exp } : null;
  } catch {
    return null;
  }
}

export function cookieHeader(value: string, maxAge: number): string {
  const secure = process.env.NODE_ENV === 'production' && process.env.COOKIE_INSECURE !== '1' ? '; Secure' : '';
  return `${COOKIE}=${value}; Path=/; HttpOnly; SameSite=Lax; Max-Age=${maxAge}${secure}`;
}

export const isManager = (roles: string[]) => roles.some(r => r === 'ROLE_MANAGER' || r === 'MANAGER');

/** Chặn yêu cầu POST từ trang web khác (bổ sung cho SameSite=Lax). */
export function sameOrigin(req: Request): boolean {
  const o = req.headers.get('origin');
  return !o || new URL(o).host === (req.headers.get('host') ?? '');
}
