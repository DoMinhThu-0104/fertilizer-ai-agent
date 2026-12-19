'use client';
import { useState } from 'react';
import { Title } from '@/components/ui';
import { useLive, Source } from '@/components/live';

type Pending = { id: number; username: string; fullName?: string | null; createdAt?: string | null };

export default function Page() {
  const { data, live, loading, reload } = useLive<Pending[]>('auth/pending');
  const [err, setErr] = useState('');
  async function decide(id: number, act: 'approve' | 'reject') {
    setErr('');
    const r = await fetch(`/api/backend/auth/users/${id}/${act}`, { method: 'POST' });
    if (!r.ok) setErr('Không thực hiện được (mã ' + r.status + ')');
    reload();
  }
  return (<>
    <Title t="Duyệt tài khoản" s="Tài khoản đăng ký mới chỉ đăng nhập được sau khi quản lý duyệt." />
    <Source live={live} loading={loading} />
    {err && <p role="alert" className="mb-3 text-sm text-danger">{err}</p>}
    {live && data && (
      <div className="card divide-y">{data.length === 0 && <p className="p-3 text-sm">Không có tài khoản chờ duyệt.</p>}
        {data.map(a => (
          <div key={a.id} className="flex flex-wrap items-center gap-3 p-3 text-sm">
            <span className="min-w-40 flex-1"><b>{a.username}</b> {a.fullName ? `· ${a.fullName}` : ''}</span>
            <span className="font-mono text-xs text-muted-fg">{(a.createdAt ?? '').replace('T', ' ').slice(0, 16)}</span>
            <button onClick={() => decide(a.id, 'approve')} className="rounded-lg bg-primary px-3 py-1.5 text-primary-fg">Duyệt</button>
            <button onClick={() => decide(a.id, 'reject')} className="rounded-lg border px-3 py-1.5">Từ chối</button>
          </div>))}
      </div>)}
  </>);
}
