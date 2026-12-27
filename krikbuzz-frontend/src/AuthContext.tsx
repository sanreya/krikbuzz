import { useCallback, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import type { AuthResponse } from './types'
import { AuthContext } from './AuthState'

const storageKey = 'krikbuzz:auth'

function readAuth(): AuthResponse | null {
  try {
    const stored = localStorage.getItem(storageKey)
    if (!stored) return null
    const value: unknown = JSON.parse(stored)
    if (typeof value === 'object' && value !== null && 'token' in value && 'user' in value
      && typeof value.token === 'string' && typeof value.user === 'object' && value.user !== null) return value as AuthResponse
  } catch {
    localStorage.removeItem(storageKey)
    localStorage.removeItem('krikbuzz:token')
  }
  return null
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [auth, setAuth] = useState<AuthResponse | null>(() => {
    const stored = readAuth()
    if (stored) localStorage.setItem('krikbuzz:token', stored.token)
    return stored
  })

  useEffect(() => {
    const clearSession = () => {
      localStorage.removeItem(storageKey)
      localStorage.removeItem('krikbuzz:token')
      setAuth(null)
    }
    window.addEventListener('krikbuzz:unauthorized', clearSession)
    return () => window.removeEventListener('krikbuzz:unauthorized', clearSession)
  }, [])

  const login = useCallback((response: AuthResponse) => {
    localStorage.setItem(storageKey, JSON.stringify(response))
    localStorage.setItem('krikbuzz:token', response.token)
    setAuth(response)
  }, [])

  const logout = useCallback(() => {
    localStorage.removeItem(storageKey)
    localStorage.removeItem('krikbuzz:token')
    setAuth(null)
  }, [])

  const value = useMemo(() => ({ user: auth?.user ?? null, login, logout }), [auth, login, logout])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
