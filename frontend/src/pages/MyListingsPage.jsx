import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getMyListings, closeListing } from '../api/listingApi'

const SECTOR_COLORS = {
  JOB:         { color: 'var(--primary)', bg: 'var(--primary-soft)' },
  INTERNSHIP:  { color: '#7a5200',        bg: '#FEF3DC' },
  FREELANCING: { color: '#5f3dc4',        bg: '#F3F0FF' },
}

export default function MyListingsPage() {
  const navigate = useNavigate()
  const [listings, setListings] = useState([])
  const [loading, setLoading] = useState(true)
  const [closing, setClosing] = useState(null)

  useEffect(() => {
    getMyListings().then((r) => setListings(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  const handleClose = async (id) => {
    setClosing(id)
    try {
      const res = await closeListing(id)
      setListings((prev) => prev.map((l) => l.id === id ? res.data : l))
    } catch {} finally { setClosing(null) }
  }

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
            <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700 }}>Your Listings</h2>
            <Link to="/listings/create" className="btn btn--primary btn--sm">+ Post Listing</Link>
          </div>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && listings.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)', marginBottom: '16px' }}>No listings yet.</p>
              <Link to="/listings/create" className="btn btn--primary">Post your first listing</Link>
            </div>
          )}

          {listings.map((listing) => {
            const c = SECTOR_COLORS[listing.sector] || {}
            return (
              <div key={listing.id} className="feed-card" style={{ cursor: 'default', marginBottom: '8px' }}>
                <div className="feed-card__header">
                  <div className="feed-card__logo" style={{ background: c.bg, color: c.color }}>
                    {listing.title?.[0] ?? '?'}
                  </div>
                  <div className="feed-card__meta">
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '8px' }}>
                      <div className="feed-card__title">{listing.title}</div>
                      <span className={`status-badge status-badge--${listing.status}`}>{listing.status}</span>
                    </div>
                    <div className="feed-card__badges" style={{ marginTop: '6px' }}>
                      <span className={`sector-pill sector-pill--${listing.sector}`}>{listing.sector}</span>
                      {listing.hasExam && <span className="exam-badge">📝 Exam</span>}
                    </div>
                  </div>
                </div>

                {listing.description && (
                  <p style={{ fontSize: '0.82rem', color: 'var(--ink-muted)', lineHeight: 1.5, marginBottom: '10px' }}>
                    {listing.description.length > 120 ? listing.description.slice(0, 120) + '…' : listing.description}
                  </p>
                )}

                {listing.requiredSkills?.length > 0 && (
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', marginBottom: '12px' }}>
                    {listing.requiredSkills.map((s) => <span key={s} className="skill-tag">{s}</span>)}
                  </div>
                )}

                <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap', borderTop: '1px solid var(--border-light)', paddingTop: '10px' }}>
                  <button className="btn btn--primary btn--sm" onClick={() => navigate(`/listings/${listing.id}/applications`)}>
                    Applications
                  </button>
                  <button className="btn btn--outline btn--sm" onClick={() => navigate(`/listings/${listing.id}/matches`)}>
                    Auto-Matches
                  </button>
                  <button className="btn btn--ghost btn--sm" onClick={() => navigate(`/listings/${listing.id}/exam/preview`)}>
                    📝 Exam Questions
                  </button>
                  <button className="btn btn--ghost btn--sm" onClick={() => navigate(`/listings/${listing.id}/exam/attempts`)}>
                    📊 Exam Results
                  </button>
                  {listing.status === 'OPEN' && (
                    <button className="btn btn--danger btn--sm" onClick={() => handleClose(listing.id)} disabled={closing === listing.id}>
                      {closing === listing.id ? 'Closing…' : 'Close'}
                    </button>
                  )}
                </div>
              </div>
            )
          })}
        </div>
      </div>
    </>
  )
}