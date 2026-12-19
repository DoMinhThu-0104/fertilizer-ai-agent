'use client';
import { useState } from 'react';
export function ActionButtons({ first, second }: { first: string; second: string }) {
  const [done, setDone] = useState<string | null>(null);
  if (done) return <span className="text-sm text-muted-fg">Đã chọn: {done} (mô phỏng, chưa ghi vào hệ thống)</span>;
  return (<div className="flex gap-2"><button className="btn btn-primary" onClick={() => setDone(first)}>{first}</button><button className="btn" onClick={() => setDone(second)}>{second}</button></div>);
}
