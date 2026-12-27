import axios from 'axios'

const baseURL = import.meta.env.VITE_API_BASE_URL || '/api'

export const api = axios.create({
  baseURL,
  headers: { 'Content-Type': 'application/json' },
})

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('krikbuzz:token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      window.dispatchEvent(new Event('krikbuzz:unauthorized'))
    }
    return Promise.reject(error)
  },
)

export function getApiError(error: unknown, fallback: string) {
  if (axios.isAxiosError(error)) {
    const data: unknown = error.response?.data
    if (typeof data === 'object' && data !== null && 'message' in data && typeof data.message === 'string') return data.message
    if (typeof data === 'object' && data !== null && 'error' in data && typeof data.error === 'string') return data.error
    if (typeof data === 'string' && data.trim()) return data
    if (error.response?.status === 401) return 'Your session has expired. Please sign in again.'
    if (!error.response) return 'Could not reach the server. Check that the backend is running and try again.'
  }
  return fallback
}
