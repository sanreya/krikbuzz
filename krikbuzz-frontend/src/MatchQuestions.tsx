import { useCallback, useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import axios from 'axios'
import { Send, Sparkles } from 'lucide-react'
import { api, getApiError } from './api'
import './MatchQuestions.css'

interface Answer {
  status: 'answered' | 'out_of_scope' | 'unavailable'
  answer: string
  throughSequence: number
}
interface Exchange extends Answer { question: string }
interface Quota { innings: number; over: number; remaining: number; limit: number }

export function MatchQuestions({ matchId }: { matchId: string }) {
  const [question, setQuestion] = useState('')
  const [exchanges, setExchanges] = useState<Exchange[]>([])
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [quota, setQuota] = useState<Quota | null>(null)
  const [quotaError, setQuotaError] = useState(false)
  const request = useRef<AbortController | null>(null)
  const refreshQuota = useCallback(async () => {
    try {
      const { data } = await api.get<Quota>(`/matches/${encodeURIComponent(matchId)}/questions/quota`)
      setQuota(data)
      setQuotaError(false)
    } catch {
      setQuota(null)
      setQuotaError(true)
    }
  }, [matchId])
  useEffect(() => {
    const initial = window.setTimeout(() => void refreshQuota(), 0)
    const timer = window.setInterval(() => void refreshQuota(), 5000)
    return () => { window.clearTimeout(initial); window.clearInterval(timer) }
  }, [refreshQuota])
  useEffect(() => () => request.current?.abort(), [])

  async function submit(event: FormEvent) {
    event.preventDefault()
    const text = question.trim()
    if (!text || request.current || !quota?.remaining) return
    const controller = new AbortController()
    request.current = controller
    setBusy(true)
    setError('')
    try {
      const { data } = await api.post<Answer>(`/matches/${encodeURIComponent(matchId)}/questions`, { question: text }, { signal: controller.signal })
      if (controller.signal.aborted) return
      setExchanges((current) => [...current.slice(-9), { ...data, question: text }])
      setQuestion('')
    } catch (e) {
      if (!controller.signal.aborted) setError(axios.isAxiosError(e) && e.response?.status === 503
        ? 'AI answers are currently unavailable. Please try again later.'
        : axios.isAxiosError(e) && e.response?.status === 429
          ? 'All 5 questions for this over have been used.'
        : getApiError(e, 'Could not answer your question. Please try again.'))
    } finally {
      if (!controller.signal.aborted) setBusy(false)
      request.current = null
      if (!controller.signal.aborted) void refreshQuota()
    }
  }

  return <div className="match-questions">
    <div className="question-heading"><span className="question-icon"><Sparkles size={20} /></span>
      <div><span className="eyebrow">MATCH ASSISTANT</span><h2>Ask AI</h2></div>
    </div>
    <p className="question-scope">Only questions about this match are answered, using the available match data. Ask each question independently.</p>
    <p className="question-progress" role="status">{quota
      ? `${quota.remaining} of ${quota.limit} questions remaining for innings ${quota.innings}, over ${quota.over}. Shared by all viewers.`
      : quotaError ? 'Question allowance is unavailable. Retrying…' : 'Loading question allowance…'}</p>
    {exchanges.length === 0 && <div className="question-examples">
      {['Who has scored the most runs so far?', 'What happened in the last few balls?'].map((example) =>
        <button type="button" key={example} onClick={() => setQuestion(example)} disabled={busy}>{example}</button>)}
    </div>}
    <div className="question-history" aria-live="polite">
      {exchanges.map((item, index) => <article className="question-exchange" key={`${index}-${item.question}`}>
        <strong>{item.question}</strong><p>{item.answer}</p>
        {item.status === 'answered' && <small>Match data through {item.throughSequence ? `ball #${item.throughSequence}` : 'pre-match setup'}</small>}
      </article>)}
      {busy && <p className="question-progress" role="status">Checking match data…</p>}
    </div>
    <form className="question-form" onSubmit={(event) => void submit(event)}>
      <label htmlFor="match-question">Your match question</label>
      <div><input id="match-question" value={question} onChange={(event) => setQuestion(event.target.value)}
        placeholder="Ask about this match" maxLength={300} disabled={busy} required />
        <button className="button button-primary" disabled={busy || !question.trim() || !quota?.remaining}><Send size={15} /> {busy ? 'Asking' : 'Ask'}</button></div>
    </form>
    {error && <p className="question-error" role="alert">{error}</p>}
  </div>
}
