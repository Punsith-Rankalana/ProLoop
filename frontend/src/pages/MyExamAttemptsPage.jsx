import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getMyAttempts } from '../api/examApi'

function ScoreRing({ score }) {
  const color = score >= 70 ? 'var(--success)' : score >= 40 ? 'var(--accent)' : 'var(--danger)'
  const size = 52, r = 21, circ = 2 * Math.PI * r
  const offset = circ - (score / 100) * circ
  return (
    <div style={{ position: 'relative', width: size, height: size, flexShrink: 0 }}>
      <svg width={size} height={size} style={{ transform: 'rotate(-90deg)' }}>
        <circle cx={size/2} cy={size/2} r={r} fill="none" stroke="var(--border)" strokeWidth="5" />
        <circle cx={size/2} cy={size/2} r={r} fill="none" stroke={color} strokeWidth="5" strokeDasharray={circ} strokeDashoffset={offset} strokeLinecap="round" style={{ transition: 'stroke-dashoffset 0.5s' }} />
      </svg>
      <span style={{ position: 'absolute', inset: 0, display: 'flex', alignItems: 'center', justifyContent: 'center', fontFamily: 'var(--font-mono)', fontSize: '0.72rem', fontWeight: 700, color }}>{score}%</span>
    </div>
  )
}

export default function MyExamAttemptsPage() {
  const navigate = useNavigate()
  const [attempts, setAttempts] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getMyAttempts().then((r) => setAttempts(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '16px' }}>My Assessments</h2>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && attempts.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)', marginBottom: '8px' }}>You haven't taken any assessments yet.</p>
              <p style={{ fontSize: '0.85rem', color: 'var(--ink-light)', marginBottom: '16px' }}>Look for the 📝 Assessment badge on listings.</p>
              <button className="btn btn--primary" onClick={() => navigate('/listings')}>Browse Listings</button>
            </div>
          )}

          {attempts.map((attempt) => {
            const date = attempt.submittedAt ? new Date(attempt.submittedAt).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : ''
            return (
              <div key={attempt.id} className="feed-card" style={{ display: 'flex', gap: '16px', alignItems: 'center', marginBottom: '8px' }} onClick={() => navigate(`/listings/${attempt.listingId}`)}>
                <ScoreRing score={attempt.score} />
                <div style={{ flex: 1, minWidth: 0 }}>
                  <div style={{ fontFamily: 'var(--font-display)', fontWeight: 600, fontSize: '0.95rem' }}>{attempt.listingTitle || 'Assessment'}</div>
                  <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)', marginTop: '2px' }}>{attempt.correctCount} multiple-choice correct · {date}{attempt.reviewStatus && !['NONE', 'REVIEWED'].includes(attempt.reviewStatus) && ' · provisional, written answers awaiting review'}</div>
                </div>
                <span style={{ fontSize: '0.78rem', color: 'var(--primary)', fontWeight: 600 }}>View →</span>
              </div>
            )
          })}
        </div>
      </div>
    </>
  )
}