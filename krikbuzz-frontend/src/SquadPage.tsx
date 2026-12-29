import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, getApiError } from './api'
import { PlayerPicker } from './PlayerPicker'
import { playerRoleLabel } from './playerRoster'
import type { RosterPlayer } from './playerRoster'
import './RosterPage.css'

type Team = { id: number; name: string; shortName: string; playerIds: number[] }
type Player = RosterPlayer
type SavedSquad = { teamId: number; playerIds: number[]; captainId: number | null }

const formatRole = (role?: string | null) =>
  role ? role.toLowerCase().replaceAll('_', ' ').replace(/^./, (letter) => letter.toUpperCase()) : ''

export function SquadPage() {
  const [teams, setTeams] = useState<Team[]>([])
  const [players, setPlayers] = useState<Player[]>([])
  const [teamId, setTeamId] = useState<number | null>(null)
  const [playerIds, setPlayerIds] = useState<number[]>([])
  const [captainId, setCaptainId] = useState<number | null>(null)
  const [loading, setLoading] = useState(true)
  const [loadedSquadTeamId, setLoadedSquadTeamId] = useState<number | null>(null)
  const [squadLoadFailed, setSquadLoadFailed] = useState(false)
  const [allPlayers, setAllPlayers] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    Promise.all([api.get<Team[]>('/admin/teams'), api.get<Player[]>('/admin/players')])
      .then(([teamResponse, playerResponse]) => {
        setTeams(teamResponse.data)
        setPlayers(playerResponse.data)
        setTeamId(teamResponse.data[0]?.id ?? null)
      })
      .catch((requestError: unknown) => setError(getApiError(requestError, 'Could not load teams and players.')))
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    if (teamId === null) return
    let cancelled = false
    api.get<SavedSquad>(`/admin/teams/${teamId}/squad`)
      .then(({ data }) => {
        if (cancelled) return
        setPlayerIds(data.playerIds)
        setCaptainId(data.captainId)
      })
      .catch((requestError: unknown) => {
        if (!cancelled) {
          setSquadLoadFailed(true)
          setError(getApiError(requestError, 'Could not load this team’s saved squad. Switch teams to retry.'))
        }
      })
      .finally(() => {
        if (!cancelled) setLoadedSquadTeamId(teamId)
      })
    return () => { cancelled = true }
  }, [teamId])

  const squadLoading = teamId !== null && loadedSquadTeamId !== teamId

  function changeTeam(nextTeamId: number | null) {
    setTeamId(nextTeamId)
    setPlayerIds([])
    setCaptainId(null)
    setLoadedSquadTeamId(null)
    setSquadLoadFailed(false)
    setAllPlayers(false)
    setError('')
    setNotice('')
  }

  function togglePlayer(playerId: number, checked: boolean) {
    if (checked) {
      setPlayerIds((current) => [...current, playerId])
    } else {
      setPlayerIds((current) => current.filter((id) => id !== playerId))
      if (captainId === playerId) setCaptainId(null)
    }
  }

  async function saveSquad(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    setNotice('')
    const selectedPlayers = players.filter((player) => playerIds.includes(player.id))
    const hasKeeper = selectedPlayers.some((player) => player.role === 'WICKET_KEEPER')
    const hasBowler = selectedPlayers.some((player) => player.role === 'BOWLER' || player.role === 'ALL_ROUNDER')
    if (teamId === null || playerIds.length !== 11 || new Set(playerIds).size !== 11 || captainId === null) {
      setError('Select 11 players and choose a captain from the playing XI.')
      return
    }
    if (!hasKeeper || !hasBowler) {
      setError('The playing XI needs a wicketkeeper and a bowler or all rounder.')
      return
    }
    setBusy(true)
    try {
      await api.put<SavedSquad>(`/admin/teams/${teamId}/squad`, { playerIds, captainId })
      const team = teams.find((item) => item.id === teamId)
      setNotice(`${team?.name ?? 'Team'} playing XI saved.`)
    } catch (requestError) {
      setError(getApiError(requestError, 'Could not save this team’s squad.'))
    } finally {
      setBusy(false)
    }
  }

  const selectedTeam = teams.find((team) => team.id === teamId)
  const selectedPlayers = players.filter((player) => playerIds.includes(player.id))

  return <div className="roster-page page-enter">
    <section className="welcome-row">
      <div><span className="eyebrow"><span className="status-dot" /> ADMINISTRATION</span>
        <h1>Team squads<span className="heading-period">.</span></h1>
        <p>Set each team’s playing XI and captain once. Scheduling will use the saved squads.</p></div>
      <Link className="button button-secondary" to="/admin/schedule">Schedule match</Link>
    </section>
    {error && <div className="form-error" role="alert">{error}</div>}
    {notice && <div className="inline-notice" role="status">{notice}</div>}
    {loading ? <p>Loading teams and players…</p> : teams.length === 0 ? (
      <section className="roster-panel"><h2>No teams to configure</h2><p>Create a team before setting up its playing XI.</p>
        <Link className="button button-secondary" to="/admin/teams">Manage teams</Link></section>
    ) : players.length === 0 ? (
      <section className="roster-panel"><h2>No players available</h2><p>Add players before setting up a team squad.</p>
        <Link className="button button-secondary" to="/admin/players">Manage players</Link></section>
    ) : <form onSubmit={saveSquad} className="roster-squad-form">
      <section className="roster-panel">
        <div className="roster-panel-head"><div><h2>Choose a team</h2><p>Select a team to manage its saved playing XI.</p></div></div>
        <div className="roster-form">
          <label>Team<select id="squad-team" name="teamId" required value={teamId ?? ''} onChange={(event) => changeTeam(Number(event.target.value) || null)}>
            {teams.map((team) => <option key={team.id} value={team.id}>{team.name} ({team.shortName})</option>)}
          </select></label>
          <label>Captain<select id="squad-captain" name="captainId" required value={captainId ?? ''} disabled={squadLoading || playerIds.length !== 11}
            onChange={(event) => setCaptainId(Number(event.target.value) || null)}>
            <option value="">Select captain</option>
            {selectedPlayers.map((player) => <option key={player.id} value={player.id}>
              {player.name}{player.role ? ` (${formatRole(player.role)})` : ''}
            </option>)}
          </select><small className="squad-field-hint">{squadLoading ? 'Loading saved squad…' : playerIds.length === 11
            ? 'Choose the captain from the playing XI.' : `Select ${11 - playerIds.length} more player${11 - playerIds.length === 1 ? '' : 's'} first.`}</small></label>
        </div>
      </section>
      <section className="roster-panel">
        <div className="roster-panel-head"><div><h2>{selectedTeam?.name ?? 'Playing XI'}</h2><p>Choose exactly 11 players. Selected players will be assigned to this team.</p></div>
          <span className="count-chip">{playerIds.length}/11</span></div>
        {squadLoading ? <p>Loading saved squad…</p> : squadLoadFailed ? <p>Switch teams to retry loading this squad.</p> : <>
          <div className="squad-requirements" aria-label="Playing XI requirements">
            <span className={selectedPlayers.some((p) => p.role === 'WICKET_KEEPER') ? 'met' : ''}>Wicketkeeper</span>
            <span className={selectedPlayers.some((p) => p.role === 'BOWLER' || p.role === 'ALL_ROUNDER') ? 'met' : ''}>Bowler or all rounder</span>
            <span className={captainId !== null ? 'met' : ''}>Captain</span>
          </div>
          <div className="squad-selected"><h3>Selected playing XI</h3>
            {selectedPlayers.length ? <ol>{selectedPlayers.map((p) => <li key={p.id}>
              <span><strong>{p.name}</strong><small>{playerRoleLabel(p.role)}{p.id === captainId ? ' · Captain' : ''}</small></span>
              <button type="button" className="player-selected-filter" onClick={() => togglePlayer(p.id, false)} aria-label={`Remove ${p.name}`}>Remove</button>
            </li>)}</ol> : <p>Select players below to build the XI.</p>}
          </div>
          <h3>Available players</h3><p className="picker-help">Select up to 11 players. Players selected from the directory will be assigned to this team.</p>
          {!!selectedTeam?.playerIds.length && <div className="squad-scope">
            <button type="button" className="player-selected-filter" aria-pressed={!allPlayers} onClick={() => setAllPlayers(false)}>Team roster</button>
            <button type="button" className="player-selected-filter" aria-pressed={allPlayers} onClick={() => setAllPlayers(true)}>All players</button>
          </div>}
          <PlayerPicker players={allPlayers || !selectedTeam?.playerIds.length ? players : players.filter((p) => selectedTeam.playerIds.includes(p.id) || playerIds.includes(p.id))}
            selectedIds={playerIds} limit={11} onToggle={togglePlayer} />
        </>}
      </section>
      <div className="roster-actions">
        <button className="button button-primary" disabled={busy || squadLoading || squadLoadFailed}>{busy ? 'Saving squad…' : 'Save team squad'}</button>
        <Link className="button button-secondary" to="/admin/schedule">Cancel</Link>
      </div>
    </form>}
  </div>
}
