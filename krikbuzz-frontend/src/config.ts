const defaultApiBaseUrl = import.meta.env.DEV
  ? '/api'
  : 'https://krikbuzz-backend.onrender.com/api'

export const apiBaseUrl = (import.meta.env.VITE_API_BASE_URL || defaultApiBaseUrl).replace(/\/$/, '')
