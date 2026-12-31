import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Khi chạy dev, Vite ở cổng 5173 chuyển các lời gọi API sang backend Python ở cổng 8000.
const backend = 'http://127.0.0.1:8000'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: { '/api': backend, '/chat': backend, '/anh': backend },
  },
  build: { outDir: 'dist', emptyOutDir: true, chunkSizeWarningLimit: 1500 },
})
