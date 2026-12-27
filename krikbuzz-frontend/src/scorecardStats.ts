import type { Ball } from './types'

export function summarizeInnings(balls: Ball[]) {
  const innings = [...new Set(balls.map((ball) => ball.innings))].sort((a, b) => a - b)
  return innings.map((number) => {
    const deliveries = balls.filter((ball) => ball.innings === number).sort((a, b) => a.seq - b.seq)
    const last = deliveries[deliveries.length - 1]
    const batters = new Map<string, { runs: number; balls: number }>()
    for (const ball of deliveries) {
      if (!ball.batter) continue
      const row = batters.get(ball.batter) ?? { runs: 0, balls: 0 }
      if (ball.legal) {
        row.runs += ball.runs
        row.balls++
      }
      batters.set(ball.batter, row)
    }
    return { number, last, batters: [...batters] }
  })
}
