import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getVacancyMatches } from '../api/matchingApi'

const TRACKS = [['', 'All'], ['JOB', 'Jobs'], ['INTERNSHIP', 'Internships'], ['FREELANCING', 'Freelance']]

function Card({ c, onOpen }) {
  const where = c.workMode === 'REMOTE' ? 'Remote'
    : [c.officeCity, c.officeCountry].filter(Boolean).join(', ') + (c.workMode === 'HYBRID' ? ' · Hybrid' : c.workMode === 'ON_SITE' ? ' · On-site' : '')
  return (
    <div className="feed-card" onClick={() => onOpen(c.id)} style={{ cursor: 'pointer', ...(c.topMatch ? { borderColor: 'var(--primary)', borderWidth: '2px' } : {}) }}>
      {c.topMatch && <div style={{ fontSize: '0.72rem', fontWeight: 700, color: 'var(--primary)', marginBottom: '4px' }}>★ TOP MATCH</div>}
      <div style={{ display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
        <div>
          <div style={{ fontWeight: 700 }}>{c.title}</div>
          <div style={{ fontSize: '0.82rem', color: 'var(--ink-muted)' }}>
            {c.companyName} · {c.sector}{c.employmentType ? ` · ${c.employmentType === 'PART_TIME' ? 'Part-time' : 'Full-time'}` : ''}{where ? ` · ${where}` : ''}
          </div>
        </div>
        <div style={{ textAlign: 'right', whiteSpace: 'nowrap' }}>
          <div style={{ fontWeight: 700, fontSize: '1.1rem' }}>{c.score == null ? '—' : `${c.score}%`}</div>
          {c.needsReview && <div style={{ fontSize: '0.7rem', color: '#7a5200' }}>Needs review</div>}
        </div>
      </div>
      <ul style={{ margin: '8px 0 0 18px', padding: 0, fontSize: '0.82rem', color: 'var(--ink-muted)' }}>
        {c.explanation.map((line) => <li key={line}>{line}</li>)}
      </ul>
    </div>
  )
}

export default function MatchesPage() {
  const navigate = useNavigate()
  const [filters, setFilters] = useState({ sector: '', remoteOnly: false, partTimeOnly: false })
  const [data, setData] = useState(null)
  const [extra, setExtra] = useState([])      // pages after the first
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState('')

  const query = (p) => ({ sector: filters.sector || undefined, remoteOnly: filters.remoteOnly, partTimeOnly: filters.partTimeOnly, page: p, size: 10 })

  useEffect(() => {
    setLoading(true); setError(''); setExtra([]); setPage(0)
    getVacancyMatches(query(0))
      .then((r) => setData(r.data))
      .catch((e) => setError(e.response?.data?.message || 'Could not load matches.'))
      .finally(() => setLoading(false))
  }, [filters]) // eslint-disable-line react-hooks/exhaustive-deps

  const loadMore = async () => {
    setLoadingMore(true)
    try {
      const r = await getVacancyMatches(query(page + 1))
      setExtra((prev) => [...prev, ...r.data.items.filter((n) => !prev.some((p) => p.id === n.id))])
      setPage(r.data.page)
      setData((d) => ({ ...d, hasMore: r.data.hasMore }))
    } catch { setError('Could not load more.') } finally { setLoadingMore(false) }
  }

  const toggle = (key) => setFilters((f) => ({ ...f, [key]: !f[key] }))
  const open = (id) => navigate(`/listings/${id}`)
  const items = data ? [...data.items, ...extra] : []

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>Best matches for you</h2>
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '12px' }}>
            Ranked from your skills, work history, projects and coursework. No AI is used, and a missing item means "not shown on your profile", not "you lack it".
          </p>

          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', marginBottom: '12px' }}>
            {TRACKS.map(([v, l]) => (
              <button key={v} className={`btn btn--sm ${filters.sector === v ? 'btn--primary' : 'btn--outline'}`} onClick={() => setFilters((f) => ({ ...f, sector: v }))}>{l}</button>
            ))}
            <button className={`btn btn--sm ${filters.remoteOnly ? 'btn--primary' : 'btn--outline'}`} onClick={() => toggle('remoteOnly')}>Remote only</button>
            <button className={`btn btn--sm ${filters.partTimeOnly ? 'btn--primary' : 'btn--outline'}`} onClick={() => toggle('partTimeOnly')}>Part-time only</button>
          </div>

          {error && <p className="error-msg">{error}</p>}
          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}
          {data?.notes?.map((n) => <div key={n} className="success-banner" style={{ background: '#FEF3DC', color: '#7a5200' }}>{n}</div>)}

          {!loading && data?.emptyState && (
            <div className="card" style={{ padding: '20px' }}>
              <p style={{ fontWeight: 600 }}>{data.emptyState.message}</p>
              {data.emptyState.suggestions.map((s) => <p key={s} style={{ fontSize: '0.85rem', color: 'var(--ink-muted)' }}>{s}</p>)}
            </div>
          )}

          {!loading && data?.topMatch && <Card c={data.topMatch} onOpen={open} />}
          {!loading && items.map((c) => <Card key={c.id} c={c} onOpen={open} />)}

          {data?.hasMore && (
            <button className="btn btn--outline" onClick={loadMore} disabled={loadingMore}>{loadingMore ? 'Loading…' : 'Show more'}</button>
          )}
          {data?.shortlistReachedCap && (
            <p style={{ fontSize: '0.8rem', color: 'var(--ink-muted)', marginTop: '8px' }}>
              Showing the best of a large set. Use the filters above to narrow it down.
            </p>
          )}
        </div>
      </div>
    </>
  )
}
