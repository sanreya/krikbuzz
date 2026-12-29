import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

const backendTarget = process.env.VITE_DEV_BACKEND_URL || 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/ws': {
        target: backendTarget,
        ws: true,
        rewrite: (path) => path.replace(/^\/ws(?=\?|$)/, '/api/matches/demo/live-socket'),
      },
      '/api': { target: backendTarget, ws: true },
    },
  },
})
