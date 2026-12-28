import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { BrowserRouter, Link, Navigate, Route, Routes, useLocation, useNavigate, useParams } from 'react-router-dom'
import {
  Activity, ArrowLeft, ArrowRight, CircleHelp, Clock3,
  LogOut, Menu, Radio, Shield, Sparkles, Trophy, UserRound, X,
} from 'lucide-react'
import { api, getApiError } from './api'
import { apiBaseUrl } from './config'
import { AuthProvider } from './AuthContext'
import { useAuth } from './useAuth'
import { RosterPage } from './RosterPage'
import type { Ball, LiveMatch, LiveMessage } from './types'
import { SchedulePage } from './SchedulePage'
import { SquadPage } from './SquadPage'
import { PredictionPanel } from './PredictionPanel'
import { FanChat } from './FanChat'
import { MatchQuestions } from './MatchQuestions'
import { InningsSummaries } from './InningsSummaries'
import { OfflineScorecardsPage, ScorecardTable } from './Scorecard'
import { readScorecard, saveScorecard } from './offlineScorecard'
import './App.css'

const lastLiveKey = 'krikbuzz:last-live'

function CricketLoader({ label = 'Getting the ground ready' }: { label?: string }) {
  return (
    <div className="loader-wrap" role="status" aria-label={label}>
      <div className="cricket-loader" aria-hidden="true">
        <span className="loader-ball" />
        <span className="loader-stumps"><i /><i /><i /><b /><b /></span>
        <span className="loader-shadow" />
      </div>
      <span className="loader-label">{label}<span className="loading-dots">...</span></span>
    </div>
  )
}

function LiveMatchRoute() {
  const { id = '' } = useParams()
  return <LiveMatchPage key={id} />
}

function Brand({ compact = false }: { compact?: boolean }) {
  return (
    <Link to="/matches" className={`brand${compact ? ' brand-compact' : ''}`} aria-label="Krikbuzz Live home">
      <span className="brand-mark"><Activity size={19} strokeWidth={2.5} /></span>
      <span>KRIK<span className="brand-accent">BUZZ</span><small>LIVE</small></span>
    </Link>
  )
}

function AppLayout() {
  const { user, logout } = useAuth()
  const [menuOpen, setMenuOpen] = useState(false)

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-inner">
          <Brand />
          <nav className={`main-nav${menuOpen ? ' nav-open' : ''}`} aria-label="Main navigation">
            <Link to="/matches" onClick={() => setMenuOpen(false)}>Matches</Link>
            <Link to="/offline-scorecards" onClick={() => setMenuOpen(false)}>Saved scorecards</Link>
            <a href="/matches#live" onClick={() => setMenuOpen(false)}>Live centre <span className="nav-live-dot" /></a>
            {user?.role === 'ADMIN' && <>
              <Link to="/admin/players" onClick={() => setMenuOpen(false)}>Players</Link>
              <Link to="/admin/teams" onClick={() => setMenuOpen(false)}>Teams</Link>
              <Link to="/admin/squads" onClick={() => setMenuOpen(false)}>Squads</Link>
              <Link to="/admin/schedule" onClick={() => setMenuOpen(false)}>Schedule</Link>
            </>}
          </nav>
          <div className="topbar-actions">
            {user?.role === 'ADMIN' && <span className="role-chip"><Shield size={13} /> Admin</span>}
            <span className="user-chip"><span className="avatar">{user?.name?.charAt(0)?.toUpperCase() || <UserRound size={15} />}</span><span className="user-name">{user?.name}</span></span>
            <button className="icon-button logout-button" onClick={logout} aria-label="Log out" title="Log out"><LogOut size={17} /></button>
          </div>
          <button className="icon-button mobile-menu-button" aria-label={menuOpen ? 'Close menu' : 'Open menu'} aria-expanded={menuOpen} onClick={() => setMenuOpen((open) => !open)}>
            {menuOpen ? <X size={20} /> : <Menu size={20} />}
          </button>
        </div>
      </header>
      <main className="page-container"><Routes>
        <Route path="/matches" element={<MatchesPage />} />
        <Route path="/matches/:id" element={<LiveMatchRoute />} />
        <Route path="/admin/players" element={user?.role === 'ADMIN' ? <RosterPage kind="players" /> : <Navigate to="/matches" replace />} />
        <Route path="/admin/teams" element={user?.role === 'ADMIN' ? <RosterPage kind="teams" /> : <Navigate to="/matches" replace />} />
        <Route path="/admin/squads" element={user?.role === 'ADMIN' ? <SquadPage /> : <Navigate to="/matches" replace />} />
        <Route path="/admin/schedule" element={user?.role === 'ADMIN' ? <SchedulePage /> : <Navigate to="/matches" replace />} />
        <Route path="*" element={<NotFoundPage />} />
      </Routes></main>
      <footer className="site-footer"><Brand compact /><span>Every delivery. Every moment.</span><span className="footer-status"><span className="status-dot" /> Match centre online</span></footer>
    </div>
  )
}

function ProtectedApp() {
  const { user } = useAuth()
  const location = useLocation()
  if (!user) return <Navigate to="/login" replace state={{ from: location }} />
  return <AppLayout />
}

function AuthPage({ mode }: { mode: 'login' | 'signup' }) {
  const isSignup = mode === 'signup'
  const { user, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: { pathname?: string } } | null)?.from?.pathname || '/matches'
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    if (isSignup && password !== confirm) {
      setError('Those passwords do not match. Give it another try.')
      return
    }
    setBusy(true)
    try {
      const response = await api.post('/auth/' + (isSignup ? 'signup' : 'login'), isSignup
        ? { name: name.trim(), email: email.trim(), password }
        : { email: email.trim(), password })
      login(response.data)
      navigate(from, { replace: true })
    } catch (requestError) {
      setError(getApiError(requestError, 'We couldn’t sign you in. Please try again.'))
    } finally {
      setBusy(false)
    }
  }

  if (user) return <Navigate to={from} replace />

  return (
    <div className="auth-shell">
      <div className="auth-art">
        <div className="auth-art-top"><Brand /><span className="eyebrow"><span className="status-dot" /> THE GAME, LIVE</span></div>
        <div className="auth-art-copy">
          <span className="eyebrow">YOUR FRONT ROW SEAT</span>
          <h1>Cricket hits<br /><em>different</em> when<br />you’re in it.</h1>
          <p>Follow every delivery. Feel every moment. The game is always on.</p>
        </div>
        <div className="auth-stadium" aria-hidden="true"><div className="auth-pitch" /><div className="auth-ball" /><div className="auth-wicket"><i /><i /><i /></div></div>
        <span className="auth-art-foot">BUILT FOR THE LOVE OF THE GAME</span>
      </div>
      <div className="auth-panel">
        <div className="auth-mobile-brand"><Brand /></div>
        <div className="auth-form-wrap">
          <div className="auth-icon"><Radio size={19} /></div>
          <span className="eyebrow">{isSignup ? 'JOIN THE CROWD' : 'WELCOME BACK'}</span>
          <h2>{isSignup ? 'Your game starts here.' : 'Good to see you.'}</h2>
          <p className="auth-subtitle">{isSignup ? 'Create an account and never miss a moment.' : 'Sign in to get back to the action.'}</p>
          <form onSubmit={submit} className="auth-form">
            {isSignup && <label>Your name<input autoComplete="name" value={name} onChange={(event) => setName(event.target.value)} placeholder="e.g. Alex Morgan" required maxLength={80} /></label>}
            <label>Email address<input type="email" autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} placeholder="you@example.com" required /></label>
            <label>Password<input type="password" autoComplete={isSignup ? 'new-password' : 'current-password'} value={password} onChange={(event) => setPassword(event.target.value)} placeholder="At least 8 characters" minLength={8} required /></label>
            {isSignup && <label>Confirm password<input type="password" autoComplete="new-password" value={confirm} onChange={(event) => setConfirm(event.target.value)} placeholder="Enter your password again" minLength={8} required /></label>}
            {error && <div className="form-error" role="alert">{error}</div>}
            <button className="button button-primary auth-submit" type="submit" disabled={busy}>
              {busy ? <span className="button-spinner" /> : null}{busy ? (isSignup ? 'Creating your account' : 'Signing you in') : (isSignup ? 'Create account' : 'Sign in')}<ArrowRight size={17} />
            </button>
          </form>
          <p className="auth-switch">{isSignup ? 'Already have an account?' : 'New to Krikbuzz?'} <Link to={isSignup ? '/login' : '/signup'}>{isSignup ? 'Sign in' : 'Create an account'}</Link></p>
          <p className="auth-switch"><Link to="/offline-scorecards">View saved scorecards</Link></p>
          <p className="auth-privacy"><Shield size={13} /> Your account details stay secure.</p>
        </div>
      </div>
    </div>
  )
}

type ScheduleEntry = { key: string; start: number; end: number; match?: LiveMatch }

function todayUpcoming(matches: LiveMatch[], now: Date): ScheduleEntry[] {
  const endOfDay = new Date(now)
  endOfDay.setHours(24, 0, 0, 0)
  const slot = 4 * 60 * 60 * 1000
  const booked = matches.flatMap((match): ScheduleEntry[] => {
    if (!match.startTime || !match.endTime || !['LIVE', 'UPCOMING'].includes(match.status ?? '')) return []
    const start = Date.parse(match.startTime)
    const end = Date.parse(match.endTime)
    return Number.isFinite(start) && Number.isFinite(end) && end > now.getTime()
      ? [{ key: match.id, start, end, match }] : []
  }).sort((a, b) => a.start - b.start)
  const entries = booked.filter((entry) => entry.match?.status === 'UPCOMING' && entry.start >= now.getTime() && entry.start < endOfDay.getTime())
  const current = booked.find((entry) => entry.start <= now.getTime() && entry.end > now.getTime())
  if (current) {
    let start = current.end
    while (start < endOfDay.getTime()) {
      const overlap = booked.find((entry) => entry.start < start + slot && entry.end > start)
      if (overlap) { start = overlap.end; continue }
      entries.push({ key: `projected-${start}`, start, end: start + slot })
      start += slot
    }
  }
  return entries.sort((a, b) => a.start - b.start)
}

function MatchesPage() {
  const { user } = useAuth()
  const [matches, setMatches] = useState<LiveMatch[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadMatches = useCallback(async () => {
    try {
      const response = await api.get<LiveMatch[]>('/matches')
      setError('')
      setMatches(response.data)
    } catch (requestError) {
      setError(getApiError(requestError, 'We couldn’t load the match feed.'))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadMatches()
    const interval = window.setInterval(() => void loadMatches(), 15000)
    return () => window.clearInterval(interval)
  }, [loadMatches])

  const liveMatches = useMemo(() => matches.filter((match) => match.status === 'LIVE'), [matches])
  const upcomingToday = todayUpcoming(matches, new Date())
  const featured = liveMatches[0] ?? matches[0]

  return (
    <div className="matches-page page-enter">
      <section className="welcome-row">
        <div><span className="eyebrow"><span className="status-dot" /> YOUR MATCH CENTRE</span><h1>Matches<span className="heading-period">.</span></h1><p>Follow every delivery. Experience every moment.</p></div>
        <div className="welcome-aside"><span className="welcome-date"><Clock3 size={15} /> Live, as it happens</span><span className="welcome-aside-note">One game. Every detail.</span></div>
      </section>

      {featured && <section className="featured-match">
        <div className="featured-orb orb-one" /><div className="featured-orb orb-two" />
        <div className="featured-main">
          <div className="featured-kicker"><span className="live-pill"><span />{featured.status === 'LIVE' ? 'LIVE NOW' : featured.status}</span><span className="featured-meta">{featured.name || 'Live match'} <span>·</span> Innings {featured.innings ?? 1}</span></div>
          <h2>{featured.name || 'Live match'}</h2>
          <p>{featured.status === 'LIVE' ? 'The action is unfolding right now.' : 'Open the match centre for the latest details.'}</p>
          <Link className="button button-primary featured-cta" to={`/matches/${featured.id}`}>Enter match centre <ArrowRight size={16} /></Link>
        </div>
        <div className="featured-score" aria-label={`${featured.runs ?? 0} runs for ${featured.wickets ?? 0} wickets`}>
          <span className="score-caption">CURRENT INNINGS</span>
          <strong>{featured.runs ?? '—'}<span>/</span>{featured.wickets ?? '—'}</strong>
          <div className="score-detail"><span>{featured.overs ?? '—'} overs</span><i /><span>RR {formatRate(featured.runRate)}</span></div>
          <div className="score-line"><span style={{ width: `${Math.min(100, Math.max(7, (Number(featured.runs) || 0) / 2))}%` }} /></div>
        </div>
        <div className="featured-decoration" aria-hidden="true"><span className="deco-ring ring-a" /><span className="deco-ring ring-b" /><span className="deco-ball" /></div>
      </section>}

      <div className="feed-heading" id="live">
        <div><span className="eyebrow">THE SCOREBOARD</span><h2>On the field <span className="count-chip">{matches.length}</span></h2></div>
        <span className="feed-refresh"><span className="refresh-pip" /> Scores update live</span>
      </div>

      {user?.role === 'ADMIN' && <div className="admin-tools">
        <div><Shield size={17} /><span><strong>Match controls</strong><small>Manage the match calendar</small></span></div>
        <Link className="button button-secondary" to="/admin/schedule">Schedule match <ArrowRight size={15} /></Link>
      </div>}

      {loading ? <div className="match-loading"><CricketLoader label="Checking the scoreboard" /></div> : error ? <ErrorPanel message={error} onRetry={() => { setLoading(true); setError(''); void loadMatches() }} /> : matches.length ? (
        <div className="match-grid">
          {matches.map((match, index) => <MatchCard key={match.id} match={match} index={index} />)}
        </div>
      ) : <EmptyState icon={<Trophy size={22} />} title="Quiet on the pitch" body="There are no matches to show just yet. Check back soon for live action." />}

      <section className="week-section">
        <div className="week-heading"><div><span className="eyebrow">COMING UP</span><h2>Today’s upcoming matches</h2></div><span className="week-label">LOCAL TIME</span></div>
        {loading ? <p className="schedule-note">Loading today’s fixtures…</p> : upcomingToday.length ? <>
          <div className="upcoming-list">{upcomingToday.map((entry) => {
            const time = new Date(entry.start).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
            const end = new Date(entry.end).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })
            const content = <><div className="week-empty-icon"><Clock3 size={18} /></div><div><strong>{entry.match?.name || 'Automatic match slot'}</strong><p>{time} – {end} · {entry.match ? 'Scheduled' : 'Estimated slot · teams pending'}</p></div>{entry.match && <ArrowRight size={16} className="week-help" />}</>
            return entry.match
              ? <Link className="week-empty upcoming-entry" key={entry.key} to={`/matches/${entry.match.id}`}>{content}</Link>
              : <div className="week-empty upcoming-entry" key={entry.key}>{content}</div>
          })}</div>
          <p className="schedule-note">Estimated slots follow the current match’s four-hour window. Teams and times may change when a fixture is booked.</p>
        </> : <div className="week-empty"><div className="week-empty-icon"><Clock3 size={18} /></div><div><strong>No upcoming fixtures today</strong><p>Scheduled matches will appear here.</p></div><CircleHelp size={17} className="week-help" /></div>}
      </section>
    </div>
  )
}

function MatchCard({ match, index }: { match: LiveMatch; index: number }) {
  const isLive = match.status === 'LIVE'
  return (
    <Link className="match-card" to={`/matches/${match.id}`} style={{ animationDelay: `${index * 80}ms` }}>
      <div className="match-card-top"><span className={`match-status${isLive ? ' is-live' : ''}`}><span />{isLive ? 'LIVE' : match.status || 'MATCH'}</span><span className="match-card-innings">INNINGS {match.innings ?? '—'}</span></div>
      <div className="match-card-teams"><div className="team-crest crest-green">{teamInitial(match.name, 0)}</div><div className="team-detail"><strong>{match.name || 'Match'}</strong><span>{match.status === 'LIVE' ? 'In progress' : match.status === 'UPCOMING' && match.startTime ? new Date(match.startTime).toLocaleString() : 'Scorecard'}</span></div><ArrowRight size={16} className="card-arrow" /></div>
      <div className="match-card-score"><strong>{match.runs ?? '—'}<span>/</span>{match.wickets ?? '—'}</strong><span className="match-card-overs">{match.overs ?? '—'} ov</span><span className="match-card-rate">RR {formatRate(match.runRate)}</span></div>
      <div className="match-card-bottom"><span>Updated live</span><span>View match <ArrowRight size={13} /></span></div>
    </Link>
  )
}

function LiveMatchPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const [score, setScore] = useState<LiveMatch | null>(null)
  const [balls, setBalls] = useState<Ball[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [connection, setConnection] = useState<'connecting' | 'live' | 'polling' | 'reconnecting' | 'disconnected'>('connecting')
  const [tab, setTab] = useState<'commentary' | 'scorecard' | 'squads' | 'questions' | 'summaries'>('commentary')
  const [eventEffect, setEventEffect] = useState('')
  const [simulating, setSimulating] = useState(false)
  const [simError, setSimError] = useState('')
  const { user } = useAuth()
  const socketRef = useRef<WebSocket | null>(null)
  const seqRef = useRef(0)
  const activeIdRef = useRef(id)
  const knownBallsRef = useRef(new Set<number>())
  const pendingCommentaryRef = useRef(new Map<number, string>())
  const shouldFollowRef = useRef(true)
  const feedRef = useRef<HTMLDivElement | null>(null)
  const reconnectTimerRef = useRef<number | undefined>(undefined)
  const reconnectCountRef = useRef(0)
  const effectTimerRef = useRef<number | undefined>(undefined)
  const canConnect = Boolean(score) && !error

  const loadMatch = useCallback(async (matchId: string) => {
    try {
      const scoreResponse = await api.get<LiveMatch>(`/matches/${encodeURIComponent(matchId)}`)
      const resolvedMatchId = scoreResponse.data.id || matchId
      const ballsResponse = await api.get<{ matchId: string; balls: Ball[] }>(`/matches/${encodeURIComponent(matchId)}/balls`)
      const data = ballsResponse?.data.balls ?? []
      const activeMatchId = ballsResponse?.data.matchId || resolvedMatchId
      setError('')
      setScore(scoreResponse.data)
      setBalls(data)
      knownBallsRef.current = new Set(data.map((ball) => ball.seq))
      pendingCommentaryRef.current.clear()
      seqRef.current = data.reduce((max, ball) => Math.max(max, ball.seq), 0)
      activeIdRef.current = activeMatchId
      persistCursor(activeIdRef.current, seqRef.current)
    } catch (requestError) {
      setError(getApiError(requestError, 'We couldn’t load this match.'))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadMatch(id)
  }, [id, loadMatch])

  useEffect(() => {
    if (score && !loading && !error) saveScorecard(score, balls)
  }, [score, balls, loading, error])

  useEffect(() => {
    if (!canConnect) return
    let disposed = false
    let pollTimer: number | undefined
    let polling = false
    const receiveBall = (ball: Ball, matchId: string) => {
      if (matchId !== activeIdRef.current || knownBallsRef.current.has(ball.seq) || ball.seq <= seqRef.current) return
      knownBallsRef.current.add(ball.seq)
      seqRef.current = ball.seq
      persistCursor(matchId, ball.seq)
      const commentary = pendingCommentaryRef.current.get(ball.seq)
      pendingCommentaryRef.current.delete(ball.seq)
      setBalls((current) => [...current, commentary ? { ...ball, commentary } : ball])
      setScore((current) => current ? {
        ...current, id: matchId, status: 'LIVE', runs: ball.total, wickets: ball.wickets,
        overs: formatOvers(ball.legalBalls),
        runRate: ball.legalBalls ? Math.round((ball.total * 600) / ball.legalBalls) / 100 : 0,
        seq: ball.seq, innings: ball.innings,
      } : current)
      setEventEffect(ball.wicket ? 'wicket' : ball.runs >= 4 ? (ball.runs >= 6 ? 'six' : 'boundary') : 'run')
      window.clearTimeout(effectTimerRef.current)
      effectTimerRef.current = window.setTimeout(() => setEventEffect(''), 1100)
      if (shouldFollowRef.current) window.requestAnimationFrame(() => feedRef.current?.scrollTo({ top: 0, behavior: 'smooth' }))
    }
    const poll = async () => {
      if (disposed || polling) return
      window.clearTimeout(pollTimer)
      polling = true
      const matchId = activeIdRef.current
      try {
        const { data } = await api.get<{ matchId: string; balls: Ball[] }>(`/matches/${encodeURIComponent(matchId)}/balls`, {
          params: { since: Math.max(0, seqRef.current - 12) },
        })
        if (disposed || socketRef.current?.readyState === WebSocket.OPEN || matchId !== activeIdRef.current) return
        if (data.matchId === matchId) {
          const lines = new Map(data.balls.map((ball) => [ball.seq, ball.commentary]))
          setBalls((current) => current.map((ball) => lines.has(ball.seq) ? { ...ball, commentary: lines.get(ball.seq)! } : ball))
          data.balls.forEach((ball) => receiveBall(ball, matchId))
        }
        setConnection('polling')
      } catch {
        if (!disposed && socketRef.current?.readyState !== WebSocket.OPEN) setConnection('disconnected')
      } finally {
        polling = false
        if (!disposed && socketRef.current?.readyState !== WebSocket.OPEN) {
          window.clearTimeout(pollTimer)
          pollTimer = window.setTimeout(() => void poll(), 3000)
        }
      }
    }
    const connect = () => {
      if (disposed) return
      setConnection(reconnectCountRef.current ? 'reconnecting' : 'connecting')
      const apiBase = new URL(apiBaseUrl, window.location.href)
      const protocol = apiBase.protocol === 'https:' ? 'wss:' : 'ws:'
      const socketBase = (import.meta.env.VITE_WS_BASE_URL as string | undefined)?.replace(/\/$/, '')
        || `${protocol}//${apiBase.host}${apiBase.pathname.replace(/\/$/, '')}`
      const socketPath = import.meta.env.DEV && !import.meta.env.VITE_WS_BASE_URL
        ? `${protocol}//${apiBase.host}/ws`
        : `${socketBase}${socketBase.endsWith('/api') ? '' : '/api'}/matches/demo/live-socket`
      const saved = readCursor()
      const cursorId = saved?.matchId === activeIdRef.current ? saved.matchId : activeIdRef.current
      const cursorSeq = saved?.matchId === cursorId ? Math.max(seqRef.current, saved.seq) : seqRef.current
      const socket = new WebSocket(`${socketPath}?matchId=${encodeURIComponent(cursorId)}&since=${cursorSeq}`)
      const updatedDuringRefresh = new Set<number>()
      socketRef.current = socket
      socket.onopen = () => {
        window.clearTimeout(pollTimer)
        reconnectCountRef.current = 0
        setConnection('live')
        // Recover commentary generated while this client was disconnected.
        void api.get<{ balls: Ball[] }>(`/matches/${encodeURIComponent(cursorId)}/balls`).then(({ data }) => {
          if (disposed || socketRef.current !== socket || activeIdRef.current !== cursorId) return
          const saved = new Map(data.balls.map((ball) => [ball.seq, ball.commentary]))
          setBalls((current) => current.map((ball) => {
            const line = saved.get(ball.seq)
            return line && !updatedDuringRefresh.has(ball.seq) ? { ...ball, commentary: line } : ball
          }))
        }).catch(() => { /* The next connection will retry recovery. */ })
      }
      socket.onmessage = (event) => {
        try {
          const message = JSON.parse(event.data) as LiveMessage
          if (message.type === 'match_changed' && message.matchId) {
            activeIdRef.current = message.matchId
            navigate(`/matches/${encodeURIComponent(message.matchId)}`, { replace: true })
            return
          }
          if (message.type === 'commentary') {
            if (message.matchId !== activeIdRef.current) return
            updatedDuringRefresh.add(message.seq)
            if (knownBallsRef.current.has(message.seq)) {
              setBalls((current) => current.map((ball) => ball.seq === message.seq ? { ...ball, commentary: message.commentary } : ball))
            } else pendingCommentaryRef.current.set(message.seq, message.commentary)
            return
          }
          if (message.type !== 'ball' || !message.ball || !message.matchId || knownBallsRef.current.has(message.ball.seq)) return
          receiveBall(message.ball, message.matchId)
        } catch {
          setConnection('disconnected')
        }
      }
      socket.onerror = () => setConnection('disconnected')
      socket.onclose = () => {
        if (disposed) return
        setConnection('reconnecting')
        void poll()
        reconnectCountRef.current += 1
        const delay = Math.min(12000, 750 * (2 ** Math.min(reconnectCountRef.current, 4)))
        reconnectTimerRef.current = window.setTimeout(connect, delay)
      }
    }
    connect()
    return () => {
      disposed = true
      window.clearTimeout(reconnectTimerRef.current)
      window.clearTimeout(pollTimer)
      window.clearTimeout(effectTimerRef.current)
      socketRef.current?.close()
      socketRef.current = null
    }
  }, [canConnect, navigate])

  async function generateBall() {
    setSimulating(true)
    setSimError('')
    try {
      await api.post(`/matches/${encodeURIComponent(activeIdRef.current)}/simulate`)
    } catch (requestError) {
      setSimError(getApiError(requestError, 'The next delivery could not be generated.'))
    } finally {
      setSimulating(false)
    }
  }

  const recent = balls.slice(-6).reverse()
  const connectionLabel = connection === 'live' || connection === 'polling' ? 'LIVE' : connection === 'connecting' || connection === 'reconnecting' ? 'RECONNECTING' : 'DISCONNECTED'
  const sortedBalls = [...balls].reverse()

  return (
    <div className="live-page page-enter">
      <div className="back-row"><button className="back-link" onClick={() => navigate('/matches')}><ArrowLeft size={15} /> All matches</button><span className="breadcrumb-dot">/</span><span>{score?.name || 'Match centre'}</span></div>
      {loading ? <div className="live-loader"><CricketLoader label="Walking out to the crease" /></div> : error ? <>
        <ErrorPanel message={error} onRetry={() => { setLoading(true); setError(''); void loadMatch(id) }} />
        {readScorecard(id) && <Link className="back-link" to={`/offline-scorecards/${encodeURIComponent(id)}`}>View saved scorecard <ArrowRight size={15} /></Link>}
      </> : score && <>
        <section className={`live-score-hero ${eventEffect ? `event-${eventEffect}` : ''}`}>
          <div className="score-hero-glow" />
          <div className="score-hero-header"><span className={`live-pill${score.status === 'LIVE' ? '' : ' status-muted'}`}><span />{score.status === 'LIVE' ? connectionLabel : score.status}</span><span className="hero-match-name">{score.name || 'Live match'}</span><span className="hero-seq">BALL #{score.seq ?? 0}</span></div>
          <div className="score-hero-content">
            <div className="score-hero-copy"><span className="eyebrow">INNINGS {score.innings ?? '—'}</span><h1>{score.name || 'Match centre'}</h1><p>Every ball, as it happens.</p></div>
            <div className="score-big"><strong key={`${score.runs}-${score.wickets}`}>{score.runs ?? '—'}<span>/</span>{score.wickets ?? '—'}</strong><div className="score-big-meta"><span>{score.overs ?? '—'} <small>OVERS</small></span><i /><span>{formatRate(score.runRate)} <small>RUN RATE</small></span></div></div>
          </div>
          <div className="score-hero-footer"><span><span className={`status-dot ${connection !== 'live' ? 'status-dot-muted' : ''}`} />{connection === 'live' ? 'Ball-by-ball connected' : connection === 'polling' ? 'Updating every 3 seconds' : connection === 'reconnecting' ? 'Restoring live connection' : connection === 'connecting' ? 'Connecting to live feed' : 'Live feed unavailable'}</span><span className="sequence-label">SEQ {score.seq ?? 0}</span></div>
          <div className="score-hero-deco" aria-hidden="true"><span /><span /><span /></div>
        </section>

        {user?.role === 'ADMIN' && <div className="simulation-panel"><div><Shield size={16} /><span><strong>Admin simulation</strong><small>Generate a delivery for this match</small></span></div><button className="button button-secondary" onClick={() => void generateBall()} disabled={simulating}>{simulating ? <span className="button-spinner" /> : <Sparkles size={15} />}{simulating ? 'Generating' : 'Generate next ball'}</button></div>}
        {simError && <div className="inline-notice error-notice" role="alert">{simError}</div>}

        <FanChat key={score.id} matchId={score.id} userName={user?.name} />
        <PredictionPanel key={score.id} matchId={score.id} canPredict={user?.role === 'FAN'}
          startTime={score.startTime}
          boundarySeq={balls.reduce((seq, ball) =>
            (ball.legal && ball.legalBalls > 0 && ball.legalBalls % 6 === 0) || ball.wickets >= 10
              ? Math.max(seq, ball.seq) : seq, 0)} />

        <section className="recent-section">
          <div className="section-heading"><div><span className="eyebrow">THE LAST SIX</span><h2>Recent balls</h2></div><span className="subtle-label">{balls.length} deliveries</span></div>
          <div className="recent-balls" aria-label="Recent deliveries">
            {recent.length ? recent.map((ball) => <BallChip key={ball.seq} ball={ball} />) : <span className="recent-empty">Waiting for the first delivery</span>}
          </div>
        </section>

        <section className="details-panel">
          <div className="tabs" role="tablist" aria-label="Match details">
            {(['commentary', 'scorecard', 'squads', 'questions', 'summaries'] as const).map((item) => <button key={item} role="tab" aria-selected={tab === item} className={`tab-button${tab === item ? ' active' : ''}`} onClick={() => setTab(item)}>{item === 'commentary' ? 'Commentary' : item === 'scorecard' ? 'Scorecard' : item === 'squads' ? 'Squads' : item === 'questions' ? 'Ask AI' : 'Innings summaries'}{item === 'commentary' && <span className="tab-count">{balls.length}</span>}</button>)}
            {tab === 'commentary' && <span className="feed-live-indicator"><span /> BALL-BY-BALL</span>}
          </div>
          {tab === 'commentary' && <div className="commentary-layout">
            <div className="commentary-title"><span className="eyebrow">PLAY BY PLAY</span><h2>From the middle</h2><p>Every delivery, in the moment.</p></div>
            <div className="commentary-feed" ref={feedRef} onScroll={(event) => { const element = event.currentTarget; shouldFollowRef.current = element.scrollTop < 40 }}>
              {sortedBalls.length ? sortedBalls.map((ball) => <CommentaryItem key={ball.seq} ball={ball} />) : <EmptyState icon={<Radio size={20} />} title="The first ball is coming" body="Live commentary will appear here with every delivery." />}
            </div>
          </div>}
          {tab === 'scorecard' && <ScorecardTable balls={balls} />}
          {tab === 'squads' && <div className="unsupported-state"><div className="unsupported-icon"><UserRound size={20} /></div><span className="eyebrow">SQUADS</span><h3>Teams are warming up</h3><p>Squad details will show here when they’re available from the match API.</p></div>}
          {tab === 'questions' && <MatchQuestions key={score.id} matchId={score.id} />}
          {tab === 'summaries' && <InningsSummaries key={score.id} matchId={score.id}
            completedCount={new Set(balls.filter((ball) => ball.legalBalls >= 120 || ball.wickets >= 10).map((ball) => ball.innings)).size} />}
        </section>
      </>}
    </div>
  )
}

function BallChip({ ball }: { ball: Ball }) {
  const className = !ball.legal ? 'extra' : ball.wicket ? 'wicket' : ball.runs >= 6 ? 'six' : ball.runs >= 4 ? 'boundary' : ball.runs === 0 ? 'dot' : 'run'
  const label = ball.wicket ? 'W' : !ball.legal ? `${ball.runs}*` : ball.runs === 0 ? '·' : ball.runs
  return <span className={`ball-chip chip-${className}`} title={`${ball.over}.${ball.delivery} · ${!ball.legal ? 'Extra · ' : ''}${ball.commentary || `${ball.runs} runs`}`}><strong>{label}</strong><small>{ball.over}.{ball.delivery}</small></span>
}

function CommentaryItem({ ball }: { ball: Ball }) {
  const type = !ball.legal ? 'EXTRA' : ball.wicket ? 'WICKET' : ball.runs >= 6 ? 'SIX' : ball.runs >= 4 ? 'FOUR' : ball.runs === 0 ? 'DOT BALL' : ball.runs === 1 ? 'SINGLE' : `${ball.runs} RUNS`
  const kind = !ball.legal ? 'extra' : ball.wicket ? 'wicket' : ball.runs >= 4 ? 'boundary' : 'normal'
  return <article className={`commentary-item commentary-${kind}`}>
    <div className="commentary-marker"><span>{ball.wicket ? 'W' : !ball.legal ? `${ball.runs}*` : ball.runs >= 4 ? ball.runs : '·'}</span></div>
    <div className="commentary-copy"><div className="commentary-meta"><span className="commentary-over">{ball.over}.{ball.delivery}</span><span className={`delivery-type type-${kind}`}>{type}</span></div><p>{ball.commentary || (ball.wicket ? 'A wicket falls.' : `${ball.runs} run${ball.runs === 1 ? '' : 's'} from the delivery.`)}</p><div className="player-line">{ball.batter || 'Batter'} <span>vs</span> {ball.bowler || 'Bowler'}</div></div>
    <time className="commentary-seq">#{ball.seq}</time>
  </article>
}

function EmptyState({ icon, title, body }: { icon: ReactNode; title: string; body: string }) {
  return <div className="empty-state"><div className="empty-icon">{icon}</div><strong>{title}</strong><p>{body}</p></div>
}

function ErrorPanel({ message, onRetry }: { message: string; onRetry: () => void }) {
  return <div className="error-panel"><div className="error-icon"><CircleHelp size={20} /></div><div><strong>We hit a snag</strong><p>{message}</p><button className="text-button" onClick={onRetry}>Try again <ArrowRight size={14} /></button></div></div>
}

function NotFoundPage() {
  return <div className="not-found"><span className="eyebrow">WRONG TURN</span><h1>That ball’s gone wide.</h1><p>The page you’re after isn’t here.</p><Link className="button button-primary" to="/matches"><ArrowLeft size={15} /> Back to matches</Link></div>
}

function AuthRoutes() {
  return <AuthProvider><BrowserRouter><Routes>
    <Route path="/offline-scorecards" element={<OfflineScorecardsPage />} />
    <Route path="/offline-scorecards/:id" element={<OfflineScorecardsPage />} />
    <Route path="/login" element={<AuthPage mode="login" />} />
    <Route path="/signup" element={<AuthPage mode="signup" />} />
    <Route path="/*" element={<ProtectedApp />} />
    <Route path="/" element={<Navigate to="/matches" replace />} />
  </Routes></BrowserRouter></AuthProvider>
}

function formatRate(rate: number | string | undefined) {
  const value = Number(rate)
  return Number.isFinite(value) ? value.toFixed(2) : '—'
}

function formatOvers(legalBalls: number) {
  return `${Math.floor(legalBalls / 6)}.${legalBalls % 6}`
}

function teamInitial(name: string | undefined, index: number) {
  const teams = (name || '').split(/\s+(?:vs|v|versus)\s+/i)
  return teams[index]?.trim().slice(0, 2).toUpperCase() || '—'
}

function readCursor(): { matchId: string; seq: number } | null {
  try {
    const cursor = localStorage.getItem(lastLiveKey)
    if (!cursor) return null
    const value: unknown = JSON.parse(cursor)
    if (typeof value === 'object' && value !== null && 'matchId' in value && 'seq' in value
      && typeof value.matchId === 'string' && typeof value.seq === 'number') {
      return { matchId: value.matchId, seq: value.seq }
    }
  } catch {
    localStorage.removeItem(lastLiveKey)
  }
  return null
}

function persistCursor(matchId: string, seq: number) {
  localStorage.setItem(lastLiveKey, JSON.stringify({ matchId, seq }))
}

export default function App() {
  return <AuthRoutes />
}
