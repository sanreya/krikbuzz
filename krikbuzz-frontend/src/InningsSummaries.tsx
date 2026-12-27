import { useEffect, useState } from 'react'
import { Sparkles } from 'lucide-react'
import { api, getApiError } from './api'
import './InningsSummaries.css'

interface Summary {
  innings: number
  battingTeam: string
  runs: number
  wickets: number
  status: 'ready' | 'pending' | 'unavailable'
  summary: string | null
  highlights: string[]
}

export function InningsSummaries({ matchId, completedCount }: { matchId: string; completedCount: number }) {
  const [items, setItems] = useState<Summary[] | null>(null)
  const [error, setError] = useState('')
  const [refreshCount, setRefreshCount] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    async function refresh() {
      try {
        const { data } = await api.get<Summary[]>(`/matches/${encodeURIComponent(matchId)}/innings-summaries`, { signal: controller.signal })
        if (controller.signal.aborted) return
        setItems(data)
        setError('')
      } catch (e) {
        if (controller.signal.aborted) return
        setError(getApiError(e, 'Could not load innings summaries.'))
      }
    }
    void refresh()
    return () => controller.abort()
  }, [matchId, completedCount, refreshCount])

  return <section className="innings-summaries">
    <div className="question-heading"><span className="question-icon"><Sparkles size={20} /></span>
      <div><span className="eyebrow">MATCH RECAP</span><h2>Innings summaries</h2></div>
    </div>
    {error && <p role="alert">{error}</p>}
    {!error && items === null && <p role="status">Loading summaries…</p>}
    {!error && items?.length === 0 && <p>Summaries and three highlights will appear when an innings ends.</p>}
    <div className="innings-summary-list" aria-live="polite">
      {items?.map((item) => <article key={item.innings} className="innings-summary-card">
        <span className="eyebrow">INNINGS {item.innings}</span>
        <h3>{item.battingTeam} · {item.runs}/{item.wickets}</h3>
        {item.status === 'ready' ? <>
          <p>{item.summary}</p>
          <ol>{item.highlights.map((highlight, index) => <li key={index}>{highlight}</li>)}</ol>
        </> : <p role="status">{item.status === 'pending' ? 'Generating the recap…' : 'AI recap is currently unavailable.'}</p>}
      </article>)}
    </div>
    {(error || items?.some((item) => item.status === 'pending')) &&
      <button className="button button-secondary" type="button" onClick={() => setRefreshCount((count) => count + 1)}>Refresh recap</button>}
  </section>
}
