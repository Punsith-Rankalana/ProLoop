import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import ScheduleInterviewModal from '../components/ScheduleInterviewModal'
import { getListing } from '../api/listingApi'
import { getListingApplications, updateApplicationStatus } from '../api/applicationApi'
import { API_ORIGIN } from '../api/client'

export default function ListingApplicationsPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [listing, setListing] = useState(null)
  const [applications, setApplications] = useState([])
  const [loading, setLoading] = useState(true)
  const [updating, setUpdating] = useState(null)
  const [scheduling, setScheduling] = useState(null)

  useEffect(() => {
    Promise.all([getListing(id), getListingApplications(id)])
      .then(([lr, ar]) => { setListing(lr.data); setApplications(ar.data) })
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [id])

  const handleStatus = async (appId, status) => {
    setUpdating(appId)
    try {
      const res = await updateApplicationStatus(appId, status)
      setApplications((prev) => prev.map((a) => a.id === appId ? res.data : a))
    } catch {} finally { setUpdating(null) }
  }

  return (
    <>
      <Navbar />
      {scheduling && (
        <ScheduleInterviewModal
          applicationId={scheduling.applicationId}
          seekerName={scheduling.seekerName}
          onClose={() => setScheduling(null)}
          onScheduled={() => setScheduling(null)}
        />
      )}
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <button className="btn btn--ghost btn--sm" style={{ marginBottom: '12px' }} onClick={() => navigate('/listings/my')}>
            ← Back to listings
          </button>

          {listing && (
            <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>
              {listing.title}
            </h2>
          )}
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '16px' }}>
            {applications.length} applicant{applications.length !== 1 ? 's' : ''}
          </p>

          {/* Tabs */}
          <div style={{ display: 'flex', gap: '4px', marginBottom: '16px', borderBottom: '1px solid var(--border)' }}>
            {[{ label: 'Applications', path: `/listings/${id}/applications` }, { label: 'Auto-Matches', path: `/listings/${id}/matches` }].map((tab) => {
              const active = window.location.pathname === tab.path
              return (
                <button key={tab.label} onClick={() => navigate(tab.path)}
                  style={{ background: 'none', border: 'none', cursor: 'pointer', padding: '8px 4px', marginRight: '20px', fontWeight: active ? 700 : 400, fontSize: '0.9rem', color: active ? 'var(--primary)' : 'var(--ink-muted)', borderBottom: active ? '2px solid var(--primary)' : '2px solid transparent' }}>
                  {tab.label}
                </button>
              )
            })}
          </div>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && applications.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)' }}>No applications yet.</p>
            </div>
          )}

          {applications.map((app) => (
            <div key={app.id} className="feed-card" style={{ cursor: 'default', marginBottom: '8px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '10px', gap: '8px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <div style={{ width: '40px', height: '40px', borderRadius: '50%', background: 'var(--primary-soft)', color: 'var(--primary)', fontWeight: 700, display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                    {app.seekerName?.[0]?.toUpperCase() ?? '?'}
                  </div>
                  <div>
                    <div style={{ fontWeight: 600, fontFamily: 'var(--font-display)' }}>{app.seekerName}</div>
                    <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                      {app.yearsOfExperience > 0 ? `${app.yearsOfExperience} yr${app.yearsOfExperience !== 1 ? 's' : ''} exp` : 'Entry level'}
                    </div>
                  </div>
                </div>
                <span className={`status-badge status-badge--${app.status}`}>{app.status}</span>
              </div>

              <div className="score-bar" style={{ marginBottom: '10px' }}>
                <div className="score-bar__track">
                  <div className="score-bar__fill" style={{ width: `${app.matchScore}%`, background: app.matchScore >= 70 ? 'var(--success)' : app.matchScore >= 40 ? 'var(--accent)' : 'var(--ink-muted)' }} />
                </div>
                <span className="score-bar__label" style={{ color: app.matchScore >= 70 ? 'var(--success)' : app.matchScore >= 40 ? 'var(--accent)' : 'var(--ink-muted)' }}>{app.matchScore}%</span>
              </div>

              {app.matchedSkills?.length > 0 && (
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', marginBottom: '10px' }}>
                  {app.matchedSkills.map((s) => <span key={s} className="skill-tag skill-tag--match">{s}</span>)}
                </div>
              )}

              {app.coverNote && (
                <p style={{ fontSize: '0.82rem', color: 'var(--ink-muted)', fontStyle: 'italic', borderLeft: '3px solid var(--border)', paddingLeft: '10px', marginBottom: '10px' }}>
                  "{app.coverNote.length > 180 ? app.coverNote.slice(0, 180) + '…' : app.coverNote}"
                </p>
              )}

              <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap', borderTop: '1px solid var(--border-light)', paddingTop: '10px' }}>
                {app.status !== 'SHORTLISTED' && (
                  <button className="btn btn--primary btn--sm" onClick={() => handleStatus(app.id, 'SHORTLISTED')} disabled={updating === app.id}>Shortlist</button>
                )}
                {app.status === 'SHORTLISTED' && (
                  <button className="btn btn--primary btn--sm" onClick={() => setScheduling({ applicationId: app.id, seekerName: app.seekerName })}>Schedule Interview</button>
                )}
                {app.status !== 'REJECTED' && (
                  <button className="btn btn--danger btn--sm" onClick={() => handleStatus(app.id, 'REJECTED')} disabled={updating === app.id}>Reject</button>
                )}
                {app.githubLink && <a href={app.githubLink} target="_blank" rel="noreferrer" className="btn btn--ghost btn--sm">GitHub ↗</a>}
                {app.cvUrl && <a href={`${API_ORIGIN}${app.cvUrl}`} target="_blank" rel="noreferrer" className="btn btn--ghost btn--sm">CV ↗</a>}
              </div>
            </div>
          ))}
        </div>
      </div>
    </>
  )
}