import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/auth': 'http://localhost:8080',
      '/facilities': 'http://localhost:8080',
      '/parking-areas': 'http://localhost:8080',
      '/slots': 'http://localhost:8080',
      '/parking-features': 'http://localhost:8080',
      '/staff': 'http://localhost:8080',
      '/pricing-rules': 'http://localhost:8080',
      '/vehicles': 'http://localhost:8080',
      '/parking': 'http://localhost:8080',
      '/sessions': 'http://localhost:8080',
      '/tickets': 'http://localhost:8080',
      '/payments': 'http://localhost:8080',
      '/reports': 'http://localhost:8080',
      '/payment-settings': 'http://localhost:8080',
      '/platform': 'http://localhost:8080',
      '/public': 'http://localhost:8080',
      '/availability': 'http://localhost:8080',
      '/ws': { target: 'ws://localhost:8080', ws: true },
    },
  },
})
