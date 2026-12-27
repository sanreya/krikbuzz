import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

const backendTarget = 'https://krikbuzz-backend.onrender.com/api'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/ws': {
        target: backendTarget,
        changeOrigin: true,
        ws: true,
        rewrite: (path) => path.replace(/^\/ws(?=\?|$)/, '/api/matches/demo/live-socket'),
        configure: (proxy) => {
          proxy.on('proxyReqWs', (proxyRequest) => {
            proxyRequest.setHeader('origin', backendTarget)
          })
        },
      },
      '/api': {
        target: backendTarget,
        changeOrigin: true,
        ws: true,
        configure: (proxy) => {
          proxy.on('proxyReqWs', (proxyRequest) => {
            proxyRequest.setHeader('origin', backendTarget)
          })
        },
      },
    },
  },
})
