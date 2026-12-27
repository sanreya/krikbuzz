import { useCallback, useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { Pencil, Plus, Trash2, X } from 'lucide-react'
import { api, getApiError } from './api'
import { PlayerPicker, PlayerAvatar, PlayerDetails, formatPlayerRole } from './PlayerPicker'
import type { RosterPlayer } from './PlayerPicker'
import { ChevronDown, UsersRound } from 'lucide-react'
import './RosterPage.css'

type Kind = 'players' | 'teams'
type Player = RosterPlayer
type Team = { id: number; name: string; shortName: string; country?: string | null; logoUrl?: string | null; playerIds: number[] }
type Form = {
  name: string; country: string; dateOfBirth: string; battingStyle: string; bowlingStyle: string
  role: string; imageUrl: string; shortName: string; logoUrl: string; playerIds: number[]
}
const emptyForm = (): Form => ({
  name: '', country: '', dateOfBirth: '', battingStyle: '', bowlingStyle: '',
  role: '', imageUrl: '', shortName: '', logoUrl: '', playerIds: [],
})
const roles = ['BATTER', 'BOWLER', 'ALL_ROUNDER', 'WICKET_KEEPER']
const pretty = (value: string) => value.toLowerCase().replaceAll('_', ' ').replace(/^./, (c) => c.toUpperCase())

export function RosterPage({ kind }: { kind: Kind }) {
  return <RosterEditor key={kind} kind={kind} />
}

function RosterEditor({ kind }: { kind: Kind }) {
  const isPlayer = kind === 'players'
  const singular = isPlayer ? 'player' : 'team'
  const [players, setPlayers] = useState<Player[]>([])
  const [teams, setTeams] = useState<Team[]>([])
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [editing, setEditing] = useState<number | 'new' | null>(null)
  const [deleting, setDeleting] = useState<number | null>(null)
  const [expanded, setExpanded] = useState<number | null>(null)
  const [form, setForm] = useState<Form>(emptyForm)
  const editorRef = useRef<HTMLElement>(null)

  useEffect(() => {
    if (editing !== null) editorRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }, [editing])

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const p = await api.get<Player[]>('/admin/players')
      setPlayers(p.data)
      if (!isPlayer) {
        const t = await api.get<Team[]>('/admin/teams')
        setTeams(t.data)
      }
      setError('')
    } catch (e) { setError(getApiError(e, 'Could not load the roster.')) }
    finally { setLoading(false) }
  }, [isPlayer])
  useEffect(() => { void load() }, [load])

  function open(item?: Player | Team) {
    const next = emptyForm()
    if (item) {
      next.name = item.name
      next.country = item.country || ''
      if ('shortName' in item) {
        next.shortName = item.shortName
        next.logoUrl = item.logoUrl || ''
        next.playerIds = [...item.playerIds]
      } else {
        next.dateOfBirth = item.dateOfBirth || ''
        next.battingStyle = item.battingStyle || ''
        next.bowlingStyle = item.bowlingStyle || ''
        next.role = item.role || ''
        next.imageUrl = item.imageUrl || ''
      }
    }
    setForm(next)
    setEditing(item?.id ?? 'new')
    setDeleting(null)
    setError('')
    setNotice('')
  }
  function field(key: keyof Omit<Form, 'playerIds'>, value: string) {
    setForm((old) => ({ ...old, [key]: value }))
  }
  async function save(event: FormEvent) {
    event.preventDefault()
    if (editing === null) return
    setBusy(true); setError(''); setNotice('')
    const payload = isPlayer
      ? { name: form.name.trim(), country: form.country.trim(), dateOfBirth: form.dateOfBirth || null,
          battingStyle: form.battingStyle, bowlingStyle: form.bowlingStyle, role: form.role || null, imageUrl: form.imageUrl }
      : { name: form.name.trim(), shortName: form.shortName.trim(), country: form.country.trim(),
          logoUrl: form.logoUrl, playerIds: form.playerIds }
    try {
      if (editing === 'new') await api.post(`/admin/${kind}`, payload)
      else await api.put(`/admin/${kind}/${editing}`, payload)
      setNotice(`${pretty(singular)} saved.`)
      setEditing(null)
      await load()
    } catch (e) { setError(getApiError(e, `Could not save the ${singular}.`)) }
    finally { setBusy(false) }
  }
  async function remove(id: number) {
    setBusy(true); setError(''); setNotice('')
    try {
      await api.delete(`/admin/${kind}/${id}`)
      setDeleting(null)
      setNotice(`${pretty(singular)} deleted.`)
      await load()
    } catch (e) { setError(getApiError(e, `Could not delete the ${singular}.`)); setDeleting(null) }
    finally { setBusy(false) }
  }
  const items: (Player | Team)[] = isPlayer ? players : teams
  return (
    <div className="roster-page page-enter">
      <section className="welcome-row">
        <div><span className="eyebrow"><span className="status-dot" /> ADMINISTRATION</span>
          <h1>{pretty(kind)}<span className="heading-period">.</span></h1>
          <p>{isPlayer ? 'Manage player profiles and playing styles.' : 'Manage team profiles and registered player rosters.'}</p></div>
        <button className="button button-primary" onClick={() => open()}><Plus size={16} /> Add {singular}</button>
      </section>
      {error && <div className="form-error" role="alert">{error}</div>}
      {notice && <div className="inline-notice" role="status">{notice}</div>}
      {editing !== null && <section className="roster-panel" ref={editorRef}>
        <div className="roster-panel-head"><h2>{editing === 'new' ? 'Add' : 'Edit'} {singular}</h2>
          <button className="icon-button" aria-label="Close form" onClick={() => setEditing(null)} disabled={busy}><X size={17} /></button></div>
        <form className="roster-form" onSubmit={save}>
          <label>Name<input required maxLength={isPlayer ? 150 : 200} value={form.name} onChange={(e) => field('name', e.target.value)} /></label>
          <label>Country<input required={isPlayer} maxLength={100} value={form.country} onChange={(e) => field('country', e.target.value)} /></label>
          {isPlayer ? <>
            <label>Date of birth<input type="date" value={form.dateOfBirth} onChange={(e) => field('dateOfBirth', e.target.value)} /></label>
            <label>Role<select value={form.role} onChange={(e) => field('role', e.target.value)}>
              <option value="">Select role</option>{roles.map((r) => <option key={r} value={r}>{pretty(r)}</option>)}
            </select></label>
            <label>Batting style<input maxLength={50} value={form.battingStyle} onChange={(e) => field('battingStyle', e.target.value)} /></label>
            <label>Bowling style<input maxLength={100} value={form.bowlingStyle} onChange={(e) => field('bowlingStyle', e.target.value)} /></label>
            <label>Image URL<input type="url" value={form.imageUrl} onChange={(e) => field('imageUrl', e.target.value)} /></label>
          </> : <>
            <label>Short name<input required maxLength={20} value={form.shortName} onChange={(e) => field('shortName', e.target.value)} /></label>
            <label>Logo URL<input type="url" value={form.logoUrl} onChange={(e) => field('logoUrl', e.target.value)} /></label>
            <section className="team-player-field">
              <div className="player-field-heading"><div><h3>Team roster</h3><p>Select registered players. Set the playing XI in Squads.</p></div>
                <span className="count-chip">{form.playerIds.length} selected</span></div>
              {players.length ? <PlayerPicker players={players} selectedIds={form.playerIds} disabled={busy}
                onChange={(playerIds) => setForm((old) => ({ ...old, playerIds }))} />
                : <p>No players available. Add players first.</p>}
            </section>
          </>}
          <div className="roster-actions"><button className="button button-primary" disabled={busy}>Save {singular}</button>
            <button type="button" className="button button-secondary" disabled={busy} onClick={() => setEditing(null)}>Cancel</button></div>
        </form>
      </section>}
      <section className="roster-panel">
        <div className="roster-panel-head"><h2>All {kind}</h2><span className="count-chip">{items.length}</span></div>
        {loading ? <p>Loading…</p> : items.length === 0 ? <p>No {kind} yet.</p> : items.map((item) =>
          <div className="roster-item" key={item.id}>
          <div className="roster-row">
            {'shortName' in item ? <div className="roster-identity">
              <span className="team-mark">{item.logoUrl ? <img src={item.logoUrl} alt="" /> : <UsersRound size={20} />}</span>
              <div><strong>{item.name}</strong><small>{[item.shortName, item.country, `${item.playerIds.length} players`].filter(Boolean).join(' · ')}</small></div>
            </div> : <div className="roster-identity"><PlayerAvatar player={item} /><div><strong>{item.name}</strong>
              <small>{[item.country, formatPlayerRole(item.role)].filter(Boolean).join(' · ')}</small></div></div>}
            {deleting === item.id ? <div className="roster-actions"><span>Delete?</span>
              <button className="button button-secondary" disabled={busy} onClick={() => void remove(item.id)}>Confirm</button>
              <button className="button button-secondary" disabled={busy} onClick={() => setDeleting(null)}>Cancel</button></div>
              : <div className="roster-actions">
                <button className="icon-button" aria-label={`View ${item.name} details`} aria-expanded={expanded === item.id}
                  onClick={() => setExpanded(expanded === item.id ? null : item.id)}><ChevronDown size={16} /></button>
                <button className="icon-button" aria-label={`Edit ${item.name}`} onClick={() => open(item)}><Pencil size={16} /></button>
                <button className="icon-button" aria-label={`Delete ${item.name}`} onClick={() => { setDeleting(item.id); setError(''); setNotice('') }}><Trash2 size={16} /></button>
              </div>}
          </div>
          {expanded === item.id && ('shortName' in item
            ? <div className="roster-expanded"><h3>Registered players</h3>
              {item.playerIds.length ? <div className="roster-detail-grid">{item.playerIds.map((id) => {
                const player = players.find((p) => p.id === id)
                return player ? <div className="player-choice" key={id}><div className="player-choice-head">
                  <PlayerAvatar player={player} /><div className="player-choice-name"><strong>{player.name}</strong><small>{formatPlayerRole(player.role)}</small></div>
                </div><PlayerDetails player={player} /></div> : null
              })}</div> : <p>No players registered.</p>}</div>
            : <div className="roster-expanded"><PlayerDetails player={item} /></div>)}
          </div>)}
      </section>
    </div>
  )
}
