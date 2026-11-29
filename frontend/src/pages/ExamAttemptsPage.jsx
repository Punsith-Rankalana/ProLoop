import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getExamForListing, getAttempts } from '../api/examApi'

export default function ExamAttemptsPage() {
  const { listingId } = useParams()
  const navigate = useNavigate()
  const [attempts, setAttempts] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getExamForListing(listingId)
      .then((res) => {
        const exam = res.data
        if (!exam?.id) { setLoading(false); return }
        return getAttempts(exam.id).then((r) => setAttempts(r.data))
      })
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [listingId])

  const avg = attempts.length ? Math.round(attempts.reduce((s, a) => s + a.score, 0) / attempts.length) : null

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <button className="btn btn--ghost btn--sm" style={{ marginBottom: '12px' }} onClick={() => navigate(`/listings/${listingId}/applications`)}>
            ← Back to applications
          </button>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>Exam Results</h2>
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '16px' }}>
            {attempts.length} submission{attempts.length !== 1 ? 's' : ''}{avg !== null && ` · Class average: ${avg}%`}
          </p>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && attempts.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)' }}>No submissions yet.</p>
            </div>
          )}

          {attempts.map((attempt, i) => (
            <div key={attempt.id} className="feed-card" style={{ cursor: 'default', marginBottom: '8px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px', gap: '8px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <div style={{ width: '36px', height: '36px', borderRadius: '50%', background: 'var(--primary-soft)', color: 'var(--primary)', fontWeight: 700, display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                    {attempt.seekerName?.[0]?.toUpperCase() ?? '?'}
                  </div>
                  <div>
                    <div style={{ fontWeight: 600, fontFamily: 'var(--font-display)' }}>{attempt.seekerName}</div>
                    <div style={{ fontSize: '0.75rem', color: 'var(--ink-muted)' }}>
                      {attempt.correctCount}/{attempt.totalQuestions} correct
                      {attempt.submittedAt && ` · ${new Date(attempt.submittedAt).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })}`}
                    </div>
                  </div>
                </div>
                <span style={{ fontSize: '0.7rem', fontFamily: 'var(--font-mono)', color: 'var(--ink-light)' }}>#{i + 1}</span>
              </div>
              <div className="score-bar">
                <div className="score-bar__track">
                  <div className="score-bar__fill" style={{ width: `${attempt.score}%`, background: attempt.score >= 70 ? 'var(--success)' : attempt.score >= 40 ? 'var(--accent)' : 'var(--danger)' }} />
                </div>
                <span className="score-bar__label" style={{ color: attempt.score >= 70 ? 'var(--success)' : attempt.score >= 40 ? 'var(--accent)' : 'var(--danger)' }}>{attempt.score}%</span>
              </div>
            </div>
          ))}
        </div>
      </div>
    </>
  )
}