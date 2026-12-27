import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { createPortal } from 'react-dom'
import { MessageCircle, Send, X } from 'lucide-react'
import { api, getApiError } from './api'
import './FanChat.css'

interface ChatMessage {
  id: number
  userId: number
  name: string
  content: string
  createdAt: string
}

function mergeMessages(current: ChatMessage[], incoming: ChatMessage[]) {
  const byId = new Map(current.map((message) => [message.id, message]))
  incoming.forEach((message) => byId.set(message.id, message))
  return [...byId.values()].sort((a, b) => a.id - b.id)
}

export function FanChat({ matchId, userName }: { matchId: string; userName?: string }) {
  const [open, setOpen] = useState(false)
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [draft, setDraft] = useState('')
  const [ready, setReady] = useState(false)
  const [sending, setSending] = useState(false)
  const [connectionError, setConnectionError] = useState('')
  const [sendError, setSendError] = useState('')
  const cursor = useRef<number | null>(null)
  const feed = useRef<HTMLDivElement>(null)
  const follow = useRef(true)
  const input = useRef<HTMLInputElement>(null)

  useEffect(() => {
    if (!open) return
    let stopped = false
    let timer: number | undefined
    async function refresh() {
      try {
        const response = await api.get<ChatMessage[]>('/matches/' + encodeURIComponent(matchId) + '/chat', {
          params: cursor.current === null ? {} : { after: cursor.current },
        })
        if (stopped) return
        const incoming = response.data
        if (incoming.length) {
          cursor.current = incoming[incoming.length - 1].id
          setMessages((current) => mergeMessages(current, incoming))
        } else if (cursor.current === null) {
          cursor.current = 0
        }
        setReady(true)
        setConnectionError('')
      } catch (error) {
        if (!stopped) setConnectionError(getApiError(error, 'Chat could not be loaded. Retrying…'))
      } finally {
        if (!stopped) timer = window.setTimeout(() => void refresh(), 1500)
      }
    }
    void refresh()
    input.current?.focus()
    return () => {
      stopped = true
      window.clearTimeout(timer)
    }
  }, [open, matchId])

  useEffect(() => {
    if (open && follow.current && feed.current) feed.current.scrollTop = feed.current.scrollHeight
  }, [messages, open])

  async function send(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const content = draft.trim()
    if (!content || sending || !ready) return
    setSending(true)
    setSendError('')
    try {
      const response = await api.post<ChatMessage>('/matches/' + encodeURIComponent(matchId) + '/chat', { text: content })
      follow.current = true
      setMessages((current) => mergeMessages(current, [response.data]))
      setDraft('')
      input.current?.focus()
    } catch (error) {
      setSendError(getApiError(error, 'Your message could not be sent. Try again.'))
    } finally {
      setSending(false)
    }
  }

  return createPortal(<aside className="fan-chat">
    {open && <section className="fan-chat-window" id="fan-chat-window" aria-label="Live fan chat">
      <header className="fan-chat-header">
        <span className="fan-chat-icon"><MessageCircle size={19} /></span>
        <div><strong>Live fan chat</strong><small><span /> Match room</small></div>
        <button type="button" className="fan-chat-close" onClick={() => setOpen(false)} aria-label="Close chat"><X size={19} /></button>
      </header>
      <div className="fan-chat-feed" ref={feed} role="log" aria-live="polite"
        onScroll={() => { const el = feed.current; if (el) follow.current = el.scrollHeight - el.scrollTop - el.clientHeight < 50 }}>
        {!ready && !connectionError && <p className="fan-chat-empty">Loading messages…</p>}
        {ready && !messages.length && <p className="fan-chat-empty">No messages yet. Start the conversation!</p>}
        {messages.map((message) => <article className="fan-chat-message" key={message.id}>
          <div className="fan-chat-message-meta"><strong>{message.name}</strong>
            <time dateTime={message.createdAt}>{new Date(message.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</time></div>
          <p>{message.content}</p>
        </article>)}
      </div>
      <form className="fan-chat-form" onSubmit={send}>
        {connectionError && <p className="fan-chat-error" role="status">{connectionError}</p>}
        {sendError && <p className="fan-chat-error" role="alert">{sendError}</p>}
        <div className="fan-chat-compose">
          <input ref={input} aria-label="Chat message" placeholder="Write a message…" value={draft}
            maxLength={500} disabled={sending} onChange={(event) => setDraft(event.target.value)} />
          <button type="submit" disabled={!ready || sending || !draft.trim()} aria-label="Send message"><Send size={17} /></button>
        </div>
        <small>{userName ? `Sending as ${userName} · ` : ` ` }5 messages per 10 seconds</small>
      </form>
    </section>}
    <button type="button" className="fan-chat-toggle" aria-expanded={open} aria-controls="fan-chat-window"
      onClick={() => setOpen((value) => !value)}>
      {open ? <X size={19} /> : <MessageCircle size={19} />}<span>{open ? 'Close chat' : 'Fan chat'}</span>
    </button>
  </aside>, document.body)
}
