import { useAuth } from '../context/AuthContext'
import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getOpenListings } from '../api/listingApi'

const SECTORS = ['ALL', 'JOB', 'INTERNSHIP', 'FREELANCING']
const SECTOR_COLORS = {
  JOB:         { color: 'var(--primary)', bg: 'var(--primary-soft)' },
  INTERNSHIP:  { color: '#7a5200',        bg: '#FEF3DC' },
  FREELANCING: { color: '#5f3dc4',        bg: '#F3F0FF' },
}

export default function ListingsPage() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const [listings, setListings] = useState([])
  const [activeSector, setActiveSector] = useState('ALL')
  const [loading, setLoading] = useState(true)
  const [query, setQuery] = useState(searchParams.get('q') || '')

  const load = (sector) => {
    setLoading(true)
    getOpenListings(sector === 'ALL' ? null : sector)
      .then((r) => setListings(r.data))
      .catch(() => {})
      .finally(() => setLoading(false))
  }

  useEffect(() => { load('ALL') }, [])

  useEffect(() => {
    setQuery(searchParams.get('q') || '')
  }, [searchParams])

  const handleSector = (s) => { setActiveSector(s); load(s) }

  const clearSearch = () => {
    setQuery('')
    searchParams.delete('q')
    setSearchParams(searchParams)
  }

  const q = query.trim().toLowerCase()
  const filteredListings = q
    ? listings.filter((l) =>
        l.title?.toLowerCase().includes(q) ||
        l.companyName?.toLowerCase().includes(q) ||
        l.requiredSkills?.some((s) => s.toLowerCase().includes(q))
      )
    : listings

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left">
          <ProfileSidebar />
          <div className="card" style={{ marginTop: '8px', padding: '16px' }}>
            <div style={{ fontFamily: 'var(--font-display)', fontWeight: 700, fontSize: '0.85rem', marginBottom: '10px', color: 'var(--ink-muted)' }}>
              FILTER BY TRACK
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
              {SECTORS.map((s) => (
                <button
                  key={s}
                  onClick={() => handleSector(s)}
                  style={{
                    textAlign: 'left', padding: '8px 10px',
                    border: 'none', borderRadius: 'var(--radius-sm)',
                    background: activeSector === s ? 'var(--primary-soft)' : 'transparent',
                    color: activeSector === s ? 'var(--primary)' : 'var(--ink)',
                    fontWeight: activeSector === s ? 700 : 400,
                    fontSize: '0.875rem', cursor: 'pointer',
                    fontFamily: 'var(--font-body)',
                  }}
                >
                  {s === 'ALL' ? 'All Tracks' : s.charAt(0) + s.slice(1).toLowerCase()}
                </button>
              ))}
            </div>
          </div>
        </div>

        <div>
          {q && (
            <div className="info-banner" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px' }}>
              <span>Showing results for <strong>"{query}"</strong></span>
              <button className="btn btn--ghost btn--sm" onClick={clearSearch}>Clear</button>
            </div>
          )}

          <div style={{ marginBottom: '12px', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1rem', fontWeight: 700 }}>
              {loading ? 'Loading…' : `${filteredListings.length} open listing${filteredListings.length !== 1 ? 's' : ''}`}
              {activeSector !== 'ALL' && ` · ${activeSector.charAt(0) + activeSector.slice(1).toLowerCase()}`}
            </h2>
            {(user?.role === 'STUDENT' || user?.role === 'FREELANCER') && (
              <button className="btn btn--outline btn--sm" onClick={() => navigate('/matches')}>Best matches for me</button>
            )}
          </div>

          {!loading && filteredListings.length === 0 && (
            <div className="card card__body" style={{ textAlign: 'center', padding: '48px' }}>
              <p style={{ color: 'var(--ink-muted)' }}>
                {q ? `No listings match "${query}".` : 'No open listings right now. Check back soon.'}
              </p>
            </div>
          )}

          {filteredListings.map((listing) => {
            const c = SECTOR_COLORS[listing.sector] || {}
            return (
              <div key={listing.id} className="feed-card" onClick={() => navigate(`/listings/${listing.id}`)}>
                <div className="feed-card__header">
                  <div className="feed-card__logo" style={{ background: c.bg, color: c.color }}>
                    {listing.companyName?.[0] ?? '?'}
                  </div>
                  <div className="feed-card__meta">
                    <div className="feed-card__title">{listing.title}</div>
                    <div className="feed-card__company">{listing.companyName}</div>
                    <div className="feed-card__badges" style={{ marginTop: '6px' }}>
                      <span className={`sector-pill sector-pill--${listing.sector}`}>{listing.sector}</span>
                      {listing.hasExam && <span className="exam-badge">📝 Assessment</span>}
                      {listing.requiredExperienceYears > 0 && (
                        <span className="skill-tag">{listing.requiredExperienceYears}+ yrs exp</span>
                      )}
                    </div>
                  </div>
                </div>

                {listing.description && (
                  <p style={{ fontSize: '0.82rem', color: 'var(--ink-muted)', lineHeight: 1.5, marginBottom: '8px' }}>
                    {listing.description.length > 140 ? listing.description.slice(0, 140) + '…' : listing.description}
                  </p>
                )}

                {listing.requiredSkills?.length > 0 && (
                  <div className="feed-card__tags">
                    {listing.requiredSkills.slice(0, 5).map((s) => (
                      <span key={s} className="skill-tag">{s}</span>
                    ))}
                    {listing.requiredSkills.length > 5 && (
                      <span className="skill-tag">+{listing.requiredSkills.length - 5} more</span>
                    )}
                  </div>
                )}
              </div>
            )
          })}
        </div>
      </div>
    </>
  )
}