import { createContext } from 'react'
import type { AuthResponse, AuthUser } from './types'

interface AuthContextValue {
  user: AuthUser | null
  login: (response: AuthResponse) => void
  logout: () => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)
