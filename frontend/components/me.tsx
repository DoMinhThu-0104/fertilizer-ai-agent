'use client';
import { useEffect, useState } from 'react';

export function useMe() {
  const [me, setMe] = useState<{ username: string; roles: string[] } | null>(null);
  useEffect(() => { fetch('/api/auth/me', { cache: 'no-store' }).then(r => (r.ok ? r.json() : null)).then(setMe).catch(() => {}); }, []);
  return { me, manager: !!me && me.roles.some(r => r === 'ROLE_MANAGER' || r === 'MANAGER') };
}

/** POST JSON qua proxy; trả về trạng thái và nội dung (nếu có). */
export async function post(path: string, body?: unknown) {
  const r = await fetch('/api/backend/' + path, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: body === undefined ? undefined : JSON.stringify(body) });
  let data: Record<string, unknown> | null = null;
  try { data = await r.json(); } catch { /* không có nội dung */ }
  return { ok: r.ok, status: r.status, data };
}

export const inputCls = 'w-full rounded-lg border bg-card px-3 py-2 text-sm';
