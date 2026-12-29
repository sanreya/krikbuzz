import { useMemo, useState } from 'react'
import { Check, Search, UserRound } from 'lucide-react'
import { playerRoleLabel } from './playerRoster'
import type { RosterPlayer } from './playerRoster'

const roles = ['BATTER', 'BOWLER', 'ALL_ROUNDER', 'WICKET_KEEPER']

export function PlayerDetails({ player }: { player: RosterPlayer }) {
  const [imageFailed, setImageFailed] = useState(false)
  const details = [
    ['Country', player.country], ['Batting', player.battingStyle], ['Bowling', player.bowlingStyle],
    ['Born', player.dateOfBirth],
  ].filter((entry) => entry[1])
  return <div className="player-details">
    <div className="player-identity">
      <span className="player-avatar">{player.imageUrl && !imageFailed
        ? <img src={player.imageUrl} alt="" onError={() => setImageFailed(true)} /> : <UserRound size={20} />}</span>
      <span><strong>{player.name}</strong><small className="player-role">{playerRoleLabel(player.role)}</small></span>
    </div>
    {details.length ? <dl className="player-facts">{details.map(([label, value]) =>
      <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
      : <small className="player-no-details">No additional details recorded</small>}
  </div>
}

export function PlayerPicker({ players, selectedIds, onToggle, limit, disabled = false }: {
  players: RosterPlayer[]; selectedIds: number[]; onToggle: (id: number, selected: boolean) => void
  limit?: number; disabled?: boolean
}) {
  const [query, setQuery] = useState('')
  const [role, setRole] = useState('')
  const [selectedOnly, setSelectedOnly] = useState(false)
  const selected = useMemo(() => new Set(selectedIds), [selectedIds])
  const visible = players.filter((player) => {
    const haystack = [player.name, player.country, player.role, playerRoleLabel(player.role), player.battingStyle, player.bowlingStyle]
      .filter(Boolean).join(' ').toLowerCase()
    return (!query.trim() || haystack.includes(query.trim().toLowerCase())) && (!role || player.role === role)
      && (!selectedOnly || selected.has(player.id))
  })
  return <div className="player-picker">
    <div className="player-picker-tools">
      <label className="player-search"><Search size={16} /><input aria-label="Search players" placeholder="Search name, country or style" value={query} onChange={(e) => setQuery(e.target.value)} /></label>
      <label className="player-role-filter"><span className="sr-only">Filter by role</span><select value={role} onChange={(e) => setRole(e.target.value)}>
        <option value="">All roles</option>{roles.map((item) => <option key={item} value={item}>{playerRoleLabel(item)}</option>)}
      </select></label>
      <button type="button" className="player-selected-filter" aria-pressed={selectedOnly} onClick={() => setSelectedOnly(!selectedOnly)}>Selected only</button>
    </div>
    <div className="player-picker-count" aria-live="polite">{selectedIds.length}{limit ? ` / ${limit}` : ''} selected · {visible.length} shown</div>
    {visible.length ? <div className="player-grid">{visible.map((player) => {
      const checked = selected.has(player.id)
      const unavailable = disabled || (!checked && limit !== undefined && selectedIds.length >= limit)
      return <label key={player.id} className={`player-card${checked ? ' is-selected' : ''}${unavailable ? ' is-disabled' : ''}`}>
        <input type="checkbox" checked={checked} disabled={unavailable} onChange={(e) => onToggle(player.id, e.target.checked)} />
        <span className="player-check" aria-hidden="true">{checked && <Check size={14} />}</span>
        <PlayerDetails player={player} />
      </label>
    })}</div> : <p className="player-empty">{players.length ? 'No players match these filters.' : 'No players available. Add players first.'}</p>}
  </div>
}
