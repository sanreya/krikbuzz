import { useMemo, useState } from 'react'
import { Check, Search, UserRound, X } from 'lucide-react'

export type RosterPlayer = {
  id: number
  name: string
  country?: string | null
  dateOfBirth?: string | null
  battingStyle?: string | null
  bowlingStyle?: string | null
  role?: string | null
  imageUrl?: string | null
}

export const playerRoles = ['BATTER', 'BOWLER', 'ALL_ROUNDER', 'WICKET_KEEPER']
export const formatPlayerRole = (role?: string | null) =>
  role ? role.toLowerCase().replaceAll('_', ' ').replace(/^./, (c) => c.toUpperCase()) : 'Role not set'

function ageFromDate(value?: string | null) {
  if (!value) return null
  const parts = value.split('-').map(Number)
  if (parts.length !== 3 || parts.some((part) => !Number.isFinite(part))) return null
  const [year, month, day] = parts
  const today = new Date()
  let age = today.getFullYear() - year
  if (today.getMonth() + 1 < month || (today.getMonth() + 1 === month && today.getDate() < day)) age--
  return age >= 0 ? age : null
}

export function PlayerAvatar({ player }: { player: RosterPlayer }) {
  const [failedUrl, setFailedUrl] = useState<string | null>(null)
  return <span className="player-avatar">
    {player.imageUrl && failedUrl !== player.imageUrl
      ? <img src={player.imageUrl} alt="" onError={() => setFailedUrl(player.imageUrl || null)} />
      : <UserRound size={20} aria-hidden="true" />}
  </span>
}

export function PlayerDetails({ player }: { player: RosterPlayer }) {
  const age = ageFromDate(player.dateOfBirth)
  return <span className="player-details">
    <span>{player.country || 'Country not set'}</span>
    <span>Batting: {player.battingStyle || 'Not set'}</span>
    <span>Bowling: {player.bowlingStyle || 'Not set'}</span>
    <span>DOB: {player.dateOfBirth || 'Not set'}{age !== null ? ` · ${age} yrs` : ''}</span>
  </span>
}

export function PlayerPicker({ players, selectedIds, onChange, limit, disabled = false }: {
  players: RosterPlayer[]
  selectedIds: number[]
  onChange: (ids: number[]) => void
  limit?: number
  disabled?: boolean
}) {
  const [query, setQuery] = useState('')
  const [role, setRole] = useState('')
  const [selectedOnly, setSelectedOnly] = useState(false)
  const selected = useMemo(() => new Set(selectedIds), [selectedIds])
  const visible = players.filter((player) => {
    const matchesQuery = [player.name, player.country, player.role, player.battingStyle, player.bowlingStyle]
      .some((value) => value?.toLowerCase().replaceAll('_', ' ').includes(query.trim().toLowerCase()))
    return matchesQuery && (!role || player.role === role) && (!selectedOnly || selected.has(player.id))
  })
  function toggle(id: number) {
    if (selected.has(id)) onChange(selectedIds.filter((value) => value !== id))
    else if (limit === undefined || selectedIds.length < limit) onChange([...selectedIds, id])
  }
  return <div className="player-picker">
    <div className="player-picker-tools">
      <label className="player-search"><Search size={16} aria-hidden="true" />
        <input aria-label="Search players" placeholder="Search name, country or style" value={query} onChange={(e) => setQuery(e.target.value)} />
        {query && <button type="button" aria-label="Clear search" onClick={() => setQuery('')}><X size={15} /></button>}
      </label>
      <select aria-label="Filter by player role" value={role} onChange={(e) => setRole(e.target.value)}>
        <option value="">All roles</option>
        {playerRoles.map((value) => <option key={value} value={value}>{formatPlayerRole(value)}</option>)}
      </select>
      <button type="button" className={`player-filter ${selectedOnly ? 'active' : ''}`} aria-pressed={selectedOnly}
        onClick={() => setSelectedOnly(!selectedOnly)}>Selected ({selectedIds.length}{limit !== undefined ? `/${limit}` : ''})</button>
    </div>
    <div className="player-picker-list">
      {visible.length === 0 ? <p className="player-empty">No players match your filters.</p> : visible.map((player) => {
        const checked = selected.has(player.id)
        const unavailable = disabled || (!checked && limit !== undefined && selectedIds.length >= limit)
        return <button type="button" key={player.id} className={`player-choice ${checked ? 'selected' : ''}`}
          aria-pressed={checked} disabled={unavailable} onClick={() => toggle(player.id)}>
          <span className="player-choice-head"><PlayerAvatar player={player} />
            <span className="player-choice-name"><strong>{player.name}</strong><small>{formatPlayerRole(player.role)}</small></span>
            <span className="player-choice-check" aria-hidden="true">{checked ? <Check size={15} /> : '+'}</span>
          </span>
          <PlayerDetails player={player} />
        </button>
      })}
    </div>
  </div>
}
