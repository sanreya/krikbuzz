import { Link, useParams } from 'react-router-dom'
import type { Ball } from './types'
import { readScorecard, savedScorecards } from './offlineScorecard'
import { summarizeInnings } from './scorecardStats'
import './Scorecard.css'

export function ScorecardTable({ balls }: { balls: Ball[] }) {
  const innings = summarizeInnings(balls)
  if (!innings.length) return <p className="scorecard-note">No deliveries have been recorded yet.</p>
  return <div className="scorecard-tables">{innings.map(({ number, last, batters }) => {
    return <section key={number} className="scorecard-innings">
      <h3>Innings {number}</h3>
      <p className="scorecard-note">{last.total}/{last.wickets} · {Math.floor(last.legalBalls / 6)}.{last.legalBalls % 6} overs</p>
      <div className="scorecard-scroll"><table><caption className="sr-only">Innings {number} batting</caption>
        <thead><tr><th scope="col">Batter</th><th scope="col">Runs</th><th scope="col">Balls</th><th scope="col">Strike rate</th></tr></thead>
        <tbody>{[...batters].map(([name, row]) => <tr key={name}><th scope="row">{name}</th><td>{row.runs}</td><td>{row.balls}</td><td>{row.balls ? (row.runs * 100 / row.balls).toFixed(2) : '—'}</td></tr>)}</tbody>
      </table></div>
    </section>
  })}</div>
}

export function OfflineScorecardsPage() {
  const { id } = useParams()
  const card = id ? readScorecard(id) : null
  const cards = id ? [] : savedScorecards()
  return <main className="offline-page">
    <Link className="back-link" to="/offline-scorecards">← Saved scorecards</Link>
    <span className="eyebrow">KRIKBUZZ LIVE</span>
    <h1>{card?.score.name || 'Saved scorecards'}</h1>
    {card ? <>
      <p className="scorecard-note">Last saved {new Date(card.savedAt).toLocaleString()}. Scores may be out of date.</p>
      <ScorecardTable balls={card.balls} />
    </> : id ? <p>This scorecard hasn’t been saved on this device.</p> : cards.length ?
      <div className="saved-scorecards">{cards.map((item) => <Link key={item.score.id} to={`/offline-scorecards/${encodeURIComponent(item.score.id)}`}>
        <strong>{item.score.name || item.score.id}</strong>
        <span>{item.score.runs ?? '—'}/{item.score.wickets ?? '—'} · Saved {new Date(item.savedAt).toLocaleString()}</span>
      </Link>)}</div> : <p>Open a match while online to save its scorecard on this device.</p>}
    <Link className="back-link" to="/matches">Match centre →</Link>
  </main>
}
