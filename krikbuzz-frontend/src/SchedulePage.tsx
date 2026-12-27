import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, getApiError } from './api'
import './RosterPage.css'

type Team = { id: number; name: string; shortName: string }

export function SchedulePage() {
  const [teams, setTeams] = useState<Team[]>([])
  const [homeTeamId, setHomeTeamId] = useState<number | null>(null)
  const [awayTeamId, setAwayTeamId] = useState<number | null>(null)
  const [start, setStart] = useState('')
  const [venue, setVenue] = useState('')
  const [error, setError] = useState('')
  const [saved, setSaved] = useState('')
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    api.get<Team[]>('/admin/teams')
      .then((response) => setTeams(response.data))
      .catch((requestError: unknown) => setError(getApiError(requestError, 'Could not load teams.')))
      .finally(() => setLoading(false))
  }, [])

  async function submit(event: FormEvent) {
    event.preventDefault()
    setError('')
    setSaved('')
    if (homeTeamId === null || awayTeamId === null || homeTeamId === awayTeamId) {
      setError('Choose different home and away teams.')
      return
    }
    const date = new Date(start)
    if (!start || !Number.isFinite(date.getTime()) || date.getTime() <= Date.now()) {
      setError('Choose a future start time.')
      return
    }
    setBusy(true)
    try {
      const response = await api.post<{ name: string; startTime: string; endTime: string }>('/matches/schedule', {
        startTime: date.toISOString(),
        venue: venue.trim(),
        home: { teamId: homeTeamId },
        away: { teamId: awayTeamId },
      })
      setSaved(`${response.data.name} scheduled for ${new Date(response.data.startTime).toLocaleString()}.`)
      setHomeTeamId(null)
      setAwayTeamId(null)
      setStart('')
      setVenue('')
    } catch (requestError) {
      setError(getApiError(requestError, 'Could not schedule the match.'))
    } finally {
      setBusy(false)
    }
  }

  function teamOptions(excludedTeamId: number | null) {
    return teams.filter((team) => team.id !== excludedTeamId)
  }

  return <div className="roster-page page-enter">
    <section className="welcome-row"><div><span className="eyebrow"><span className="status-dot" /> ADMINISTRATION</span>
      <h1>Schedule match<span className="heading-period">.</span></h1>
      <p>Choose home and away teams. Each team’s saved squad will play.</p></div>
      <Link className="button button-secondary" to="/admin/squads">Manage squads</Link>
    </section>
    {error && <div className="form-error" role="alert">{error}</div>}
    {saved && <div className="inline-notice" role="status">{saved} <Link to="/matches">View matches</Link></div>}
    {loading ? <p>Loading teams…</p> : teams.length < 2 ? (
      <section className="roster-panel"><h2>Two teams are needed</h2><p>Create at least two teams and configure their squads before scheduling a match.</p>
        <div className="roster-actions"><Link className="button button-secondary" to="/admin/teams">Manage teams</Link>
          <Link className="button button-secondary" to="/admin/squads">Manage squads</Link></div>
      </section>
    ) : <form onSubmit={submit} className="roster-page">
      <section className="roster-panel">
        <div className="roster-panel-head"><h2>Match details</h2></div>
        <div className="roster-form">
          <label>Home team<select required value={homeTeamId ?? ''} onChange={(event) => setHomeTeamId(Number(event.target.value) || null)}>
            <option value="">Select home team</option>
            {teamOptions(awayTeamId).map((team) => <option key={team.id} value={team.id}>{team.name} ({team.shortName})</option>)}
          </select></label>
          <label>Away team<select required value={awayTeamId ?? ''} onChange={(event) => setAwayTeamId(Number(event.target.value) || null)}>
            <option value="">Select away team</option>
            {teamOptions(homeTeamId).map((team) => <option key={team.id} value={team.id}>{team.name} ({team.shortName})</option>)}
          </select></label>
          <label>Start time (your local time)<input type="datetime-local" required value={start} onChange={(event) => setStart(event.target.value)} /></label>
          <label>Venue<input maxLength={150} value={venue} onChange={(event) => setVenue(event.target.value)} /></label>
        </div>
        <p>Each match reserves four hours. Teams use their saved playing XI and captain.</p>
      </section>
      <div className="roster-actions"><button className="button button-primary" disabled={busy}>{busy ? 'Scheduling…' : 'Schedule match'}</button>
        <Link className="button button-secondary" to="/matches">Cancel</Link></div>
    </form>}
  </div>
}
