import { useCallback, useEffect, useState } from 'react'
import { Medal, Trophy } from 'lucide-react'
import { api, getApiError } from './api'

type Bucket = '0-5' | '6-10' | '11+'
interface WindowState {
  open: boolean
  innings?: number
  over?: number
  closesAt?: string
  myBucket?: Bucket | null
  myPoints?: number | null
  actualRuns?: number | null
}
interface Leader { userId: number; name: string; points: number; correctGuesses: number; totalResponseMs: number }
const choices: { value: Bucket; label: string }[] = [
  { value: '0-5', label: '0–5 runs' },
  { value: '6-10', label: '6–10 runs' },
  { value: '11+', label: '11+ runs' },
]

export function PredictionPanel({ matchId, canPredict, boundarySeq, startTime }: {
  matchId: string
  canPredict: boolean
  boundarySeq: number
  startTime?: string | null
}) {
  const [windowState, setWindowState] = useState<WindowState | null>(null)
  const [leaders, setLeaders] = useState<Leader[]>([])
  const [now, setNow] = useState(Date.now())
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const refresh = useCallback(async (signal: AbortSignal) => {
    try {
      const [state, board] = await Promise.all([
        api.get<WindowState>(`/matches/${encodeURIComponent(matchId)}/predictions`, { signal }),
        api.get<Leader[]>(`/matches/${encodeURIComponent(matchId)}/leaderboard`, { signal }),
      ])
      if (signal.aborted) return false
      setWindowState(state.data)
      setLeaders(board.data)
      setError('')
      return Boolean(state.data.closesAt)
    } catch (e) {
      if (!signal.aborted) setError(getApiError(e, 'Could not load predictions.'))
      return false
    }
  }, [matchId])
  useEffect(() => {
    const controller = new AbortController()
    let retry: number | undefined
    const startsAt = startTime ? Date.parse(startTime) : NaN
    const futureStart = Number.isFinite(startsAt) && startsAt > Date.now()
    void refresh(controller.signal).then((hasWindow) => {
      if (!controller.signal.aborted && !hasWindow && !futureStart) {
        retry = window.setTimeout(() => void refresh(controller.signal), 4000)
      }
    })
    const startTimer = futureStart
      ? window.setTimeout(() => void refresh(controller.signal), Math.min(startsAt - Date.now() + 4000, 2147483647))
      : undefined
    const clock = window.setInterval(() => setNow(Date.now()), 1000)
    return () => {
      controller.abort()
      window.clearTimeout(retry)
      window.clearTimeout(startTimer)
      window.clearInterval(clock)
    }
  }, [refresh, boundarySeq, canPredict, startTime])
  const seconds = windowState?.closesAt ? Math.max(0, Math.ceil((Date.parse(windowState.closesAt) - now) / 1000)) : 0
  const open = Boolean(windowState?.open && seconds > 0)
  const countdown = `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`
  async function submit(bucket: Bucket) {
    if (!windowState?.innings || !windowState.over) return
    const { innings, over } = windowState
    setBusy(true)
    setError('')
    try {
      await api.post(`/matches/${encodeURIComponent(matchId)}/predictions`, {
        innings, over, bucket,
      })
      setWindowState((current) => current && current.innings === innings && current.over === over
        ? { ...current, myBucket: bucket } : current)
    } catch (e) {
      setError(getApiError(e, 'Could not save your prediction.'))
    } finally { setBusy(false) }
  }
  return <section className="prediction-panel details-panel">
    <div className="prediction-main">
      <div className="prediction-heading">
        <div><span className="eyebrow"><span className="status-dot" /> FAN PREDICTIONS</span><h2>Predict the next over</h2></div>
        {open && <span className="prediction-timer" role="timer">{countdown}<small>LEFT</small></span>}
      </div>
      {open ? <>
        <div className="prediction-over">INNINGS {windowState?.innings} <span /> OVER {windowState?.over}</div>
        <p className="prediction-prompt">How many runs will they score? Include extras.</p>
        {windowState?.myBucket ? <div className="prediction-locked">Prediction locked in <strong>{choices.find(c => c.value === windowState.myBucket)?.label}</strong></div> :
          canPredict ? <div className="prediction-choices">{choices.map((choice) =>
            <button key={choice.value} className="prediction-choice" disabled={busy} onClick={() => void submit(choice.value)}>
              <span>{choice.label}</span><small>{choice.value === '0-5' ? 'A quiet over' : choice.value === '6-10' ? 'Keep the board ticking' : 'A big over'}</small>
            </button>)}</div>
            : <p className="prediction-status">Fan accounts can submit predictions.</p>}
      </> : <div className="prediction-closed">
        <span className="prediction-state-icon"><Trophy size={17} /></span>
        <p>{windowState?.actualRuns != null
          ? `Over ${windowState.over} finished with ${windowState.actualRuns} runs.`
          : windowState?.closesAt ? 'Predictions are closed. Play resumes shortly.' : 'Waiting for the next prediction window.'}</p>
      </div>}
      {error && <p className="prediction-error" role="alert">{error}</p>}
      <p className="prediction-rules">10 points for an exact bucket · 3 for an adjacent bucket</p>
    </div>
    <aside className="prediction-leaderboard" aria-label="Match leaderboard">
      <div className="leaderboard-heading">
        <span className="leaderboard-icon"><Trophy size={16} /></span>
        <div><span className="eyebrow">MATCH RANKINGS</span><h3>Leaderboard</h3></div>
        <span className="leaderboard-count">{leaders.length}</span>
      </div>
      <p className="leaderboard-caption">Exact guesses · ranked by score, then speed</p>
      {leaders.length ? <ol className="prediction-leaders">{leaders.map((leader, index) =>
        <li key={leader.userId} className={index < 3 ? `leader-rank-${index + 1}` : ''}>
          <span className="leader-rank">{index === 0 ? <Trophy size={14} /> : index === 1 ? <Medal size={14} /> : index === 2 ? <Medal size={14} /> : String(index + 1).padStart(2, '0')}</span>
          <span className="leader-details"><strong>{leader.name}</strong><small>{leader.correctGuesses} exact · {(leader.totalResponseMs / 1000).toFixed(1)}s total</small></span>
          <strong className="leader-points">{leader.points}<small>PTS</small></strong>
        </li>)}</ol>
        : <div className="leaderboard-empty"><span className="leaderboard-empty-icon"><Medal size={17} /></span><strong>It’s anyone’s game</strong><p>Correct predictions will climb the board after an over finishes.</p></div>}
    </aside>
  </section>
}
