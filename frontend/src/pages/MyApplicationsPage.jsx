import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getMyApplications } from '../api/applicationApi'

const SECTOR_COLORS = {
  JOB:         { color: 'var(--primary)', bg: 'var(--primary-soft)' },
  INTERNSHIP:  { color: '#7a5200',        bg: '#FEF3DC' },
  FREELANCING: { color: '#5f3dc4',        bg: '#F3F0FF' },
}

export default function MyApplicationsPage() {
  const navigate = useNavigate()
  const [applications, setApplications] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getMyApplications().then((r) => setApplications(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '16px' }}>
            My Applications
          </h2>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && applications.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)', marginBottom: '16px' }}>No applications yet.</p>
              <button className="btn btn--primary" onClick={() => navigate('/listings')}>Browse listings</button>
            </div>
          )}

          {applications.map((app) => {
            const c = SECTOR_COLORS[app.listingSector] || {}
            const date = app.appliedAt ? new Date(app.appliedAt).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : ''
            return (
              <div key={app.id} className="feed-card" style={{ cursor: 'default' }}>
                <div className="feed-card__header">
                  <div className="feed-card__logo" style={{ background: c.bg, color: c.color }}>
                    {app.companyName?.[0] ?? '?'}
                  </div>
                  <div className="feed-card__meta">
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '8px' }}>
                      <div className="feed-card__title" style={{ cursor: 'pointer' }} onClick={() => navigate(`/listings/${app.listingId}`)}>
                        {app.listingTitle || 'Unknown role'}
                      </div>
                      <span className={`status-badge status-badge--${app.status}`}>{app.status}</span>
                    </div>
                    <div className="feed-card__company">{app.companyName} · Applied {date}</div>
                    <div className="feed-card__badges">
                      {app.listingSector && <span className={`sector-pill sector-pill--${app.listingSector}`}>{app.listingSector}</span>}
                      {app.matchScore > 0 && <span className="skill-tag">Match: {app.matchScore}%</span>}
                    </div>
                  </div>
                </div>

                {app.matchedSkills?.length > 0 && (
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', marginBottom: '8px' }}>
                    {app.matchedSkills.map((s) => <span key={s} className="skill-tag skill-tag--match">{s}</span>)}
                  </div>
                )}

                {app.coverNote && (
                  <p style={{ fontSize: '0.82rem', color: 'var(--ink-muted)', fontStyle: 'italic', borderLeft: '3px solid var(--border)', paddingLeft: '10px', marginBottom: '8px' }}>
                    "{app.coverNote.length > 180 ? app.coverNote.slice(0, 180) + '…' : app.coverNote}"
                  </p>
                )}

                <button className="btn btn--ghost btn--sm" onClick={() => navigate(`/listings/${app.listingId}`)}>
                  View listing
                </button>
              </div>
            )
          })}
        </div>
      </div>
    </>
  )
}