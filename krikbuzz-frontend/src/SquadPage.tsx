import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, getApiError } from './api'
import { PlayerPicker } from './PlayerPicker'
import type { RosterPlayer } from './PlayerPicker'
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
  const [failedSquadTeamId, setFailedSquadTeamId] = useState<number | null>(null)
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
        setLoadedSquadTeamId(teamId)
      })
      .catch((requestError: unknown) => {
        if (!cancelled) {
          setError(getApiError(requestError, 'Could not load this team’s saved squad.'))
          setFailedSquadTeamId(teamId)
        }
      })
    return () => { cancelled = true }
  }, [teamId])

  const squadLoading = teamId !== null && loadedSquadTeamId !== teamId && failedSquadTeamId !== teamId

  function changeTeam(nextTeamId: number | null) {
    setTeamId(nextTeamId)
    setPlayerIds([])
    setCaptainId(null)
    setLoadedSquadTeamId(null)
    setFailedSquadTeamId(null)
    setError('')
    setNotice('')
  }

  async function saveSquad(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (teamId === null || loadedSquadTeamId !== teamId) return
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
  const availablePlayers = players.filter((player) => selectedTeam?.playerIds.includes(player.id) || playerIds.includes(player.id))

  return <div className="roster-page page-enter">
    <section className="welcome-row">
      <div><span className="eyebrow"><span className="status-dot" /> ADMINISTRATION</span>
        <h1>Team squads<span className="heading-period">.</span></h1>
        <p>Choose a playing XI and captain from each team’s roster. Scheduling uses the saved XI.</p></div>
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
        {squadLoading ? <p>Loading saved squad…</p> : failedSquadTeamId === teamId ? <p>Unable to load this squad. Select another team and return to retry.</p>
          : availablePlayers.length ? <PlayerPicker key={teamId} players={availablePlayers} selectedIds={playerIds} limit={11} disabled={busy}
            onChange={(ids) => { setPlayerIds(ids); if (captainId !== null && !ids.includes(captainId)) setCaptainId(null) }} />
          : <p>No registered players. <Link to="/admin/teams">Manage the team roster</Link> first.</p>}
        <p>The XI needs at least one wicketkeeper and one bowler or all rounder.</p>
      </section>
      <div className="roster-actions">
        <button className="button button-primary" disabled={busy || squadLoading || loadedSquadTeamId !== teamId}>{busy ? 'Saving squad…' : 'Save team squad'}</button>
        <Link className="button button-secondary" to="/admin/schedule">Cancel</Link>
      </div>
    </form>}
  </div>
}
