'use client';

import { useEffect, useRef, useState } from 'react';

declare global {
  interface Window {
    google?: {
      accounts?: {
        id?: {
          initialize: (cfg: { client_id: string; callback: (res: { credential?: string }) => void }) => void;
          renderButton: (el: HTMLElement, opts: Record<string, unknown>) => void;
        };
      };
    };
  }
}

type Props = {
  onSuccess: () => void;
  onError: (msg: string) => void;
};

/**
 * Nút đăng nhập Google Identity Services (AUTH-01).
 * Chỉ hiển thị khi bật cờ NEXT_PUBLIC_GOOGLE_AUTH_ENABLED=true và có NEXT_PUBLIC_GOOGLE_CLIENT_ID.
 */
export function GoogleSignInButton({ onSuccess, onError }: Props) {
  const enabled = process.env.NEXT_PUBLIC_GOOGLE_AUTH_ENABLED === 'true';
  const clientId = process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID ?? '';
  const containerRef = useRef<HTMLDivElement>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!enabled || !clientId) return;

    function initButton() {
      if (!window.google?.accounts?.id || !containerRef.current) return;
      containerRef.current.innerHTML = '';
      window.google.accounts.id.initialize({
        client_id: clientId,
        callback: async (res) => {
          if (!res.credential) {
            onError('Không nhận được mã xác thực từ Google.');
            return;
          }
          setBusy(true);
          try {
            const r = await fetch('/api/auth/google', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ idToken: res.credential }),
            });
            const j = await r.json().catch(() => ({}));
            if (!r.ok) {
              onError(j.error ?? 'Đăng nhập Google không thành công.');
              return;
            }
            onSuccess();
          } catch {
            onError('Không kết nối được máy chủ.');
          } finally {
            setBusy(false);
          }
        },
      });
      const isDark = document.documentElement.classList.contains('dark');
      window.google.accounts.id.renderButton(containerRef.current, {
        theme: isDark ? 'filled_black' : 'outline',
        size: 'large',
        width: 320,
        text: 'continue_with',
        locale: 'vi',
      });
    }

    if (window.google?.accounts?.id) {
      initButton();
      return;
    }

    const existing = document.getElementById('google-gsi-client');
    if (existing) {
      existing.addEventListener('load', initButton);
      return () => existing.removeEventListener('load', initButton);
    }

    const script = document.createElement('script');
    script.id = 'google-gsi-client';
    script.src = 'https://accounts.google.com/gsi/client';
    script.async = true;
    script.defer = true;
    script.addEventListener('load', initButton);
    document.head.appendChild(script);
    return () => script.removeEventListener('load', initButton);
  }, [enabled, clientId, onError, onSuccess]);

  if (!enabled || !clientId) return null;

  return (
    <div className="space-y-3 pt-1">
      <div className="relative flex items-center">
        <div className="flex-grow border-t" />
        <span className="shrink-0 px-3 text-xs text-muted-fg">Hoặc tiếp tục với</span>
        <div className="flex-grow border-t" />
      </div>
      <div className={`flex justify-center ${busy ? 'pointer-events-none opacity-60' : ''}`}>
        <div ref={containerRef} aria-label="Đăng nhập với Google" />
      </div>
    </div>
  );
}
