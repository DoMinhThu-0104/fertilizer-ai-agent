'use client';

import Link from 'next/link';
import { AlertTriangle, RotateCcw } from 'lucide-react';

export default function ErrorPage({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <div className="grid min-h-[60vh] place-items-center p-4">
      <div className="card w-full max-w-md space-y-4 p-6 text-center">
        <span className="mx-auto grid size-12 place-items-center rounded-full bg-danger/15 text-danger">
          <AlertTriangle size={22} />
        </span>
        <div>
          <h2 className="text-lg font-bold">Đã có lỗi xảy ra</h2>
          <p className="mt-1 text-sm text-muted-fg">{error.message || 'Không thể tải trang này. Vui lòng thử lại.'}</p>
        </div>
        <div className="flex justify-center gap-2">
          <button onClick={reset} className="btn btn-primary"><RotateCcw size={15} />Thử lại</button>
          <Link href="/" className="btn">Về Tổng quan</Link>
        </div>
      </div>
    </div>
  );
}
