import { useEffect, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import VacancyCard from '../components/VacancyCard'
import { sendChatAction, sendChatMessage } from '../api/chatApi'

const FILTER_LABELS = { sector: (v) => v.toLowerCase(), employmentType: (v) => (v === 'PART_TIME' ? 'part-time' : 'full-time'), workMode: (v) => v.toLowerCase().replace('_', '-'), category: (v) => v.toLowerCase().replace(/_/g, ' ') }

function Section({ title, items, tone }) {
  if (!items?.length) return null
  return (
    <div style={{ marginTop: '10px' }}>
      <div style={{ fontWeight: 700, fontSize: '0.85rem', color: tone }}>{title}</div>
      <ul style={{ margin: '4px 0 0 18px', padding: 0, fontSize: '0.85rem' }}>
        {items.map((i) => <li key={i.label} style={{ marginBottom: '4px' }}><b>{i.label}</b>: {i.detail}</li>)}
      </ul>
    </div>
  )
}

function FitReport({ r }) {
  return (
    <div className="card" style={{ padding: '14px', marginTop: '8px' }}>
      <div style={{ fontWeight: 700 }}>{r.vacancyTitle}{r.score != null && ` — ${r.score}% match`}</div>
      <div style={{ fontSize: '0.75rem', color: 'var(--ink-muted)' }}>Based on your {r.source}. {r.needsReview && 'Some evidence is missing, so this is a rough guide.'}</div>
      <Section title="Already supported" items={r.supported} tone="#1a7f4b" />
      <Section title="Required skills to address" items={r.needsAttention} tone="#b3261e" />
      <Section title="Would strengthen your application" items={r.couldStrengthen} tone="#7a5200" />
      {r.experience?.length > 0 && <p style={{ fontSize: '0.85rem', marginTop: '10px' }}>{r.experience.join(' ')}</p>}
      {r.notes?.map((n) => <p key={n} style={{ fontSize: '0.8rem', color: 'var(--ink-muted)' }}>{n}</p>)}
    </div>
  )
}

export default function ChatPage() {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const [sessionId, setSessionId] = useState(null)
  const [messages, setMessages] = useState([])   // { role, text, reply? }
  const [filters, setFilters] = useState({})
  const [selected, setSelected] = useState(null)
  const [suggested, setSuggested] = useState(['Find matches', 'Find internships'])
  const [input, setInput] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const endRef = useRef(null)
  const started = useRef(false)

  useEffect(() => { endRef.current?.scrollIntoView({ behavior: 'smooth' }) }, [messages])

  const handle = (label, request) => {
    setBusy(true); setError('')
    setMessages((m) => [...m, { role: 'user', text: label }])
    return request
      .then((res) => {
        const r = res.data
        setSessionId(r.sessionId); setFilters(r.filters || {}); setSelected(r.selected); setSuggested(r.suggestedActions || [])
        setMessages((m) => [...m, { role: 'assistant', text: r.reply, reply: r }])
      })
      .catch((e) => setError(e.response?.data?.message || 'The assistant could not answer. Please try again.'))
      .finally(() => setBusy(false))
  }

  const say = (text, listingId) => handle(text, sendChatMessage({ sessionId, message: text, selectedListingId: listingId }))
  const act = (action, listingId) => handle(
    { FIND_MATCHES: 'Find matches', FIND_INTERNSHIPS: 'Find internships', CHECK_FIT: 'Check my fit' }[action],
    sendChatAction({ action, sessionId, listingId }))

  // Arriving from "Check my fit" on a card elsewhere in the app.
  useEffect(() => {
    const fit = params.get('fit')
    if (fit && !started.current) { started.current = true; act('CHECK_FIT', fit) }
  }, []) // eslint-disable-line react-hooks/exhaustive-deps

  const submit = (e) => {
    e.preventDefault()
    const text = input.trim()
    if (!text || busy) return
    setInput(''); say(text)
  }

  const chip = (label) => {
    if (label === 'Find matches') return act('FIND_MATCHES')
    if (label === 'Find internships') return act('FIND_INTERNSHIPS')
    if (label === 'Check my fit') return act('CHECK_FIT', selected?.id)
    return say(label, selected?.id)
  }

  const activeFilters = Object.entries(filters).filter(([, v]) => v)

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>ProLoop assistant</h2>
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '12px' }}>
            Find matches, narrow them down, check your fit and see what to improve. It reads your profile and never changes anything.
          </p>

          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', marginBottom: '10px' }}>
            <button className="btn btn--primary btn--sm" disabled={busy} onClick={() => act('FIND_MATCHES')}>Find matches</button>
            <button className="btn btn--outline btn--sm" disabled={busy} onClick={() => act('FIND_INTERNSHIPS')}>Find internships</button>
            <button className="btn btn--outline btn--sm" disabled={busy} onClick={() => act('CHECK_FIT', selected?.id)}>Check my fit</button>
          </div>

          {(activeFilters.length > 0 || selected) && (
            <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap', marginBottom: '10px', fontSize: '0.8rem' }}>
              {activeFilters.length > 0 && <span style={{ color: 'var(--ink-muted)' }}>Filters: <b>{activeFilters.map(([k, v]) => FILTER_LABELS[k](v)).join(', ')}</b></span>}
              {activeFilters.length > 0 && <button className="btn btn--ghost btn--sm" disabled={busy} onClick={() => say('clear filters')}>Clear filters</button>}
              {selected && <span style={{ color: 'var(--ink-muted)' }}>Selected: <b>{selected.title}</b> at {selected.companyName}</span>}
            </div>
          )}

          <div className="card" style={{ padding: '14px', minHeight: '240px' }}>
            {messages.length === 0 && <p style={{ color: 'var(--ink-muted)' }}>Try “What jobs or internships match me?”, “show me part-time roles”, or “remote only”.</p>}
            {messages.map((m, i) => (
              <div key={i} style={{ marginBottom: '14px', textAlign: m.role === 'user' ? 'right' : 'left' }}>
                <div style={{ display: 'inline-block', maxWidth: '92%', textAlign: 'left', padding: '8px 12px', borderRadius: '12px',
                  background: m.role === 'user' ? 'var(--primary)' : 'var(--surface-2, #f3f4f6)', color: m.role === 'user' ? '#fff' : 'inherit' }}>
                  {m.text}
                </div>
                {m.reply?.fitReport && <FitReport r={m.reply.fitReport} />}
                {m.reply?.cards?.map((c) => (
                  <div key={c.id} style={{ marginTop: '8px' }}>
                    <VacancyCard c={c} onOpen={(id) => navigate(`/listings/${id}`)} onCheckFit={(id) => act('CHECK_FIT', id)} />
                  </div>
                ))}
              </div>
            ))}
            {busy && <p style={{ color: 'var(--ink-muted)' }}>Thinking…</p>}
            <div ref={endRef} />
          </div>

          {error && <p className="error-msg">{error}</p>}

          <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap', margin: '10px 0' }}>
            {suggested.map((s) => <button key={s} className="btn btn--ghost btn--sm" disabled={busy} onClick={() => chip(s)}>{s}</button>)}
          </div>

          <form onSubmit={submit} style={{ display: 'flex', gap: '8px' }}>
            <input value={input} onChange={(e) => setInput(e.target.value)} placeholder="Ask about jobs, internships or your fit…" maxLength={2000} style={{ flex: 1 }} />
            <button className="btn btn--primary" disabled={busy || !input.trim()}>Send</button>
          </form>
        </div>
      </div>
    </>
  )
}
