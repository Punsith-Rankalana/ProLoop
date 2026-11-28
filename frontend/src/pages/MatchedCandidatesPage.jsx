import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getMatches, getListing } from '../api/listingApi'
import { getSeekerRatings } from '../api/ratingApi'
import { API_ORIGIN } from '../api/client'

export default function MatchedCandidatesPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [listing, setListing] = useState(null)
  const [candidates, setCandidates] = useState([])
  const [ratingsMap, setRatingsMap] = useState({})
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    Promise.all([getListing(id), getMatches(id)])
      .then(([lr, mr]) => {
        setListing(lr.data)
        const cands = mr.data
        setCandidates(cands)
        Promise.allSettled(cands.map((c) => getSeekerRatings(c.userId))).then((results) => {
          const map = {}
          results.forEach((r, i) => { if (r.status === 'fulfilled') map[cands[i].userId] = r.value.data })
          setRatingsMap(map)
        })
      })
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [id])

  return (
    <>
      <Navbar />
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

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Finding matches…</p>}

          {!loading && candidates.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)', fontWeight: 600 }}>No matches found yet.</p>
            </div>
          )}

          {candidates.map((c, i) => (
            <div key={c.userId} className="feed-card" style={{ cursor: 'default', marginBottom: '8px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '10px', gap: '8px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <div style={{ width: '40px', height: '40px', borderRadius: '50%', background: 'var(--primary-soft)', color: 'var(--primary)', fontWeight: 700, display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                    {c.name?.[0]?.toUpperCase() ?? '?'}
                  </div>
                  <div>
                    <div style={{ fontWeight: 600, fontFamily: 'var(--font-display)' }}>{c.name}</div>
                    {ratingsMap[c.userId]?.totalRatings > 0 ? (
                      <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                        ⭐ {ratingsMap[c.userId].averageScore.toFixed(1)} ({ratingsMap[c.userId].totalRatings})
                      </div>
                    ) : (
                      <div style={{ fontSize: '0.78rem', color: 'var(--ink-light)' }}>No ratings yet</div>
                    )}
                  </div>
                </div>
                <span style={{ fontSize: '0.7rem', fontFamily: 'var(--font-mono)', color: 'var(--ink-light)' }}>#{i + 1}</span>
              </div>

              <div className="score-bar" style={{ marginBottom: '10px' }}>
                <div className="score-bar__track">
                  <div className="score-bar__fill" style={{ width: `${c.matchScore}%`, background: c.matchScore >= 70 ? 'var(--success)' : c.matchScore >= 40 ? 'var(--accent)' : 'var(--ink-muted)' }} />
                </div>
                <span className="score-bar__label" style={{ color: c.matchScore >= 70 ? 'var(--success)' : c.matchScore >= 40 ? 'var(--accent)' : 'var(--ink-muted)' }}>{c.matchScore}%</span>
              </div>

              {c.matchedSkills?.length > 0 && (
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', marginBottom: '8px' }}>
                  {c.matchedSkills.map((s) => <span key={s} className="skill-tag skill-tag--match">{s}</span>)}
                </div>
              )}

              <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                {c.githubLink && <a href={c.githubLink} target="_blank" rel="noreferrer" className="btn btn--ghost btn--sm">GitHub ↗</a>}
                {c.cvUrl && <a href={`${API_ORIGIN}${c.cvUrl}`} target="_blank" rel="noreferrer" className="btn btn--ghost btn--sm">CV ↗</a>}
              </div>
            </div>
          ))}
        </div>
      </div>
    </>
  )
}