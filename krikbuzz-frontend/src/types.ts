export interface AuthUser {
  id: number
  email: string
  name: string
  role: 'FAN' | 'ADMIN'
}

export interface AuthResponse {
  token: string
  user: AuthUser
}

export interface LiveMatch {
  id: string
  startTime?: string | null
  endTime?: string | null
  name?: string
  status?: string
  runs?: number
  wickets?: number
  overs?: string
  runRate?: number
  seq?: number
  innings?: number
}

export interface Ball {
  seq: number
  innings: number
  over: number
  delivery: number
  legal: boolean
  runs: number
  wicket: boolean
  batter: string
  bowler: string
  total: number
  wickets: number
  legalBalls: number
  commentary: string
  createdAt: number
  matchId: string
}

export type LiveMessage =
  | { type: 'ball'; matchId: string; seq: number; ball: Ball }
  | { type: 'commentary'; matchId: string; seq: number; commentary: string }
  | { type: 'match_changed'; matchId: string }

export interface MatchCreationResponse {
  id: string
  matchName: string
  status: string
}
