import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'

test('summarizes innings separately and excludes wides from batting figures', async () => {
  const server = await createServer({ configFile: false, server: { middlewareMode: true }, appType: 'custom' })
  try {
    const { summarizeInnings } = await server.ssrLoadModule('/src/scorecardStats.ts')
    const result = summarizeInnings([
      { seq: 3, innings: 2, batter: 'A', legal: true, runs: 4, total: 4, wickets: 0, legalBalls: 1 },
      { seq: 2, innings: 1, batter: 'A', legal: true, runs: 2, total: 3, wickets: 0, legalBalls: 1 },
      { seq: 1, innings: 1, batter: 'A', legal: false, runs: 1, total: 1, wickets: 0, legalBalls: 0 },
    ])
    assert.deepEqual(result.map((inning) => inning.number), [1, 2])
    assert.deepEqual(result[0].batters, [['A', { runs: 2, balls: 1 }]])
    assert.equal(result[0].last.total, 3)
    assert.deepEqual(result[1].batters, [['A', { runs: 4, balls: 1 }]])
    assert.deepEqual(summarizeInnings([]), [])
  } finally {
    await server.close()
  }
})
