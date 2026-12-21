'use client';
import { useCallback, useEffect, useRef, useState } from 'react';

export type Live<T> = { data: T | null; live: boolean; loading: boolean; reload: () => void };

/**
 * Lấy dữ liệu thật qua proxy; nếu backend chưa cấu hình hoặc lỗi thì live=false để trang dùng dữ liệu mẫu.
 * refreshMs > 0: tự tải lại định kỳ (chỉ khi tab đang mở), không hiện lại trạng thái "Đang tải".
 */
export function useLive<T>(path: string, refreshMs = 0): Live<T> {
  const [data, setData] = useState<T | null>(null);
  const [live, setLive] = useState(false);
  const [loading, setLoading] = useState(true);
  const [n, setN] = useState(0);
  const shown = useRef<string | null>(null);
  useEffect(() => {
    let off = false;
    const silent = shown.current === path;
    if (!silent) setLoading(true);
    fetch(`/api/backend/${path}`, { cache: 'no-store' })
      .then(r => (r.ok ? r.json() : Promise.reject(r.status)))
      .then(d => { if (!off) { setData(d); setLive(true); shown.current = path; } })
      .catch(() => { if (!off && !silent) { setData(null); setLive(false); } })
      .finally(() => { if (!off) setLoading(false); });
    return () => { off = true; };
  }, [path, n]);
  useEffect(() => {
    if (refreshMs <= 0) return;
    const t = setInterval(() => { if (document.visibilityState === 'visible') setN(x => x + 1); }, refreshMs);
    return () => clearInterval(t);
  }, [refreshMs]);
  const reload = useCallback(() => setN(x => x + 1), []);
  return { data, live, loading, reload };
}

export function Source({ live, loading }: { live: boolean; loading: boolean }) {
  if (loading) return <div className="mb-3 text-xs text-muted-fg">Đang tải…</div>;
  return live
    ? <div role="status" className="mb-3 rounded-lg border border-primary/40 bg-primary/10 px-3 py-2 text-xs"><b>DỮ LIỆU THẬT</b> từ backend.</div>
    : <div role="status" className="mb-3 rounded-lg border border-warn/40 bg-warn/10 px-3 py-2 text-xs"><b>Không nối được backend</b> (chưa cấu hình BACKEND_URL hoặc backend tắt). Đang hiện dữ liệu mẫu bên dưới.</div>;
}
