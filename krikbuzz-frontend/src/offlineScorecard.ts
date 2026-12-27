import type { Ball, LiveMatch } from './types'

export interface ScorecardSnapshot {
  score: LiveMatch
  balls: Ball[]
  savedAt: number
}

const prefix = 'krikbuzz:scorecard:'

export function saveScorecard(score: LiveMatch, balls: Ball[]) {
  if (!score.id || !navigator.onLine) return
  try {
    const snapshot: ScorecardSnapshot = { score, balls, savedAt: Date.now() }
    localStorage.setItem(prefix + score.id, JSON.stringify(snapshot))
  } catch {
    // Storage may be unavailable or full. The live score remains usable.
  }
}

export function readScorecard(id: string): ScorecardSnapshot | null {
  try {
    const raw = localStorage.getItem(prefix + id)
    if (!raw) return null
    const data = JSON.parse(raw) as ScorecardSnapshot
    return data.score?.id === id && Array.isArray(data.balls) && Number.isFinite(data.savedAt) ? data : null
  } catch {
    return null
  }
}

export function savedScorecards(): ScorecardSnapshot[] {
  const cards: ScorecardSnapshot[] = []
  try {
    for (let index = 0; index < localStorage.length; index++) {
      const key = localStorage.key(index)
      if (!key?.startsWith(prefix)) continue
      const card = readScorecard(key.slice(prefix.length))
      if (card) cards.push(card)
    }
  } catch {
    return []
  }
  return cards.sort((a, b) => b.savedAt - a.savedAt)
}
