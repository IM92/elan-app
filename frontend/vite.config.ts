import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    // Keeps the browser's own address, or the server takes the waitlist form for one from a foreign website.
    proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: false } },
  },
  test: { environment: 'jsdom' },
})
