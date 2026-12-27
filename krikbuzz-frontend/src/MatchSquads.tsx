import { useEffect, useState } from 'react'
import { UsersRound } from 'lucide-react'
import { api, getApiError } from './api'
import { PlayerAvatar, formatPlayerRole } from './PlayerPicker'
import type { RosterPlayer } from './PlayerPicker'
import './MatchSquads.css'

type SquadPlayer = RosterPlayer & { captain: boolean; wicketkeeper: boolean }
type MatchTeam = {
  id: number
  name: string
  shortName: string
  logoUrl?: string | null
  home: boolean
  players: SquadPlayer[]
}

export function MatchSquads({ matchId }: { matchId: string }) {
  const [teams, setTeams] = useState<MatchTeam[] | null>(null)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    async function load() {
      try {
        const { data } = await api.get<MatchTeam[]>(`/matches/${encodeURIComponent(matchId)}/squads`, { signal: controller.signal })
        if (controller.signal.aborted) return
        setTeams(data)
        setError('')
      } catch (e) {
        if (!controller.signal.aborted) setError(getApiError(e, 'Could not load the match squads.'))
      }
    }
    void load()
    return () => controller.abort()
  }, [matchId, attempt])

  return <section className="match-squads">
    <div className="match-squads-heading">
      <span className="eyebrow"><UsersRound size={15} aria-hidden="true" /> MATCH LINEUP</span>
      <h2>Playing XIs</h2>
      <p>Players selected for this match.</p>
    </div>
    {error ? <div role="alert" className="match-squads-message"><p>{error}</p>
      <button className="button button-secondary" type="button" onClick={() => { setError(''); setTeams(null); setAttempt((n) => n + 1) }}>Try again</button>
    </div> : teams === null ? <p role="status" className="match-squads-message">Loading squads…</p>
      : teams.length === 0 ? <p className="match-squads-message">No squads have been recorded for this match.</p>
      : <div className="match-squads-grid">{teams.map((team) => <article className="match-squad-card" key={team.id}>
        <header className="match-squad-header">
          <span className="match-squad-mark">{team.logoUrl
            ? <img src={team.logoUrl} alt="" onError={(e) => { e.currentTarget.style.display = 'none' }} />
            : null}<span>{team.shortName}</span></span>
          <div><small>{team.home ? 'Home' : 'Away'}</small><h3>{team.name}</h3></div>
          <span className="match-squad-count">{team.players.length} players</span>
        </header>
        {team.players.length ? <ol className="match-squad-list">{team.players.map((player, index) => <li key={player.id}>
          <span className="match-squad-number">{String(index + 1).padStart(2, '0')}</span>
          <PlayerAvatar player={player} />
          <div className="match-squad-player"><strong>{player.name}</strong>
            <small>{formatPlayerRole(player.role)}{player.country ? ` · ${player.country}` : ''}</small></div>
          <div className="match-squad-badges">
            {player.captain && <span title="Captain" aria-label="Captain">C</span>}
            {player.wicketkeeper && <span title="Wicketkeeper" aria-label="Wicketkeeper">WK</span>}
          </div>
        </li>)}</ol> : <p className="match-squads-message">No playing XI recorded for this team.</p>}
      </article>)}</div>}
  </section>
}
