const isProd = process.env.NODE_ENV === 'production';
const googleEnabled = process.env.NEXT_PUBLIC_GOOGLE_AUTH_ENABLED === 'true';

const securityHeaders = [
  { key: 'X-Frame-Options', value: 'DENY' },
  { key: 'X-Content-Type-Options', value: 'nosniff' },
  { key: 'Referrer-Policy', value: 'strict-origin-when-cross-origin' },
  { key: 'Permissions-Policy', value: 'camera=(), microphone=(), geolocation=()' },
];

if (isProd) {
  const scriptSrc = googleEnabled
    ? "script-src 'self' 'unsafe-inline' https://accounts.google.com/gsi/client"
    : "script-src 'self' 'unsafe-inline'";
  const styleSrc = googleEnabled
    ? "style-src 'self' 'unsafe-inline' https://accounts.google.com/gsi/style"
    : "style-src 'self' 'unsafe-inline'";
  const connectSrc = googleEnabled
    ? "connect-src 'self' https://accounts.google.com/gsi/"
    : "connect-src 'self'";
  const frameSrc = googleEnabled
    ? "frame-src https://accounts.google.com/gsi/"
    : "frame-src 'none'";

  securityHeaders.push(
    { key: 'Strict-Transport-Security', value: 'max-age=31536000' },
    {
      key: 'Content-Security-Policy',
      value: [
        "default-src 'self'",
        scriptSrc,
        styleSrc,
        "img-src 'self' data: blob:",
        "font-src 'self' data:",
        connectSrc,
        frameSrc,
        "worker-src 'self'",
        "manifest-src 'self'",
        "object-src 'none'",
        "base-uri 'self'",
        "form-action 'self'",
        "frame-ancestors 'none'",
      ].join('; '),
    },
  );
}

/** @type {import('next').NextConfig} */
const nextConfig = {
  compress: true,
  reactStrictMode: true,
  poweredByHeader: false,
  async headers() {
    return [
      {
        source: '/:path*',
        headers: securityHeaders,
      },
    ];
  },
};

export default nextConfig;
