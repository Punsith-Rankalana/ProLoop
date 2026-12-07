import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getListingAttempts, reviewAttempt } from '../api/examApi'

export default function ExamAttemptsPage() {
  const { listingId } = useParams()
  const navigate = useNavigate()
  const [attempts, setAttempts] = useState([])
  const [loading, setLoading] = useState(true)
  const [marks, setMarks] = useState({})   // `${attemptId}:${questionIndex}` -> { points, comment }
  const [saving, setSaving] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    getListingAttempts(listingId)
      .then((r) => setAttempts(r.data))
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [listingId])

  const setMark = (id, qi, patch) => setMarks((m) => ({ ...m, [`${id}:${qi}`]: { ...(m[`${id}:${qi}`] || {}), ...patch } }))

  const saveReview = async (attempt) => {
    const scores = (attempt.reviewItems || [])
      .map((it) => ({ it, m: marks[`${attempt.id}:${it.index}`] }))
      .filter(({ m }) => m && m.points !== undefined && m.points !== '')
      .map(({ it, m }) => ({ questionIndex: it.index, points: Number(m.points), comment: m.comment || null }))
    if (scores.length === 0) { setError('Enter points for at least one written answer.'); return }
    setSaving(attempt.id); setError('')
    try {
      const res = await reviewAttempt(attempt.id, scores)
      setAttempts((prev) => prev.map((a) => (a.id === attempt.id ? res.data : a)))
    } catch (e) { setError(e.response?.data?.message || 'Could not save the marks.') }
    finally { setSaving(null) }
  }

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

          {error && <p className="error-msg">{error}</p>}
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
                      {attempt.correctCount} multiple-choice correct{attempt.reviewStatus && !['NONE', 'REVIEWED'].includes(attempt.reviewStatus) && ' · needs review (score is provisional)'}{attempt.examVersion > 0 && ` · exam v${attempt.examVersion}`}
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

              {attempt.reviewItems?.length > 0 && attempt.reviewItems.map((it) => {
                const saved = attempt.manualScores?.find((m) => m.questionIndex === it.index)
                const cur = marks[`${attempt.id}:${it.index}`] || {}
                return (
                  <div key={it.index} style={{ marginTop: '12px', padding: '10px', background: 'var(--surface-2, #f7f7f8)', borderRadius: '8px', fontSize: '0.85rem' }}>
                    <b>Q{it.index + 1}. {it.text}</b>
                    <p style={{ whiteSpace: 'pre-wrap', margin: '6px 0', padding: '8px', background: '#fff', borderRadius: '6px', border: '1px solid var(--border)' }}>
                      {attempt.textAnswers?.[it.index] || <i style={{ color: 'var(--ink-muted)' }}>No answer written.</i>}
                    </p>
                    <div style={{ color: 'var(--ink-muted)' }}>
                      Rubric: {it.rubric?.map((r) => `${r.criterion} (${r.points})`).join(' · ')}
                      {it.answerKey && <div>Key: {it.answerKey}</div>}
                    </div>
                    <div style={{ display: 'flex', gap: '8px', alignItems: 'center', marginTop: '6px', flexWrap: 'wrap' }}>
                      <label>Points (0–{it.points}){' '}
                        <input type="number" min="0" max={it.points} style={{ width: '70px' }}
                          value={cur.points ?? saved?.points ?? ''} onChange={(e) => setMark(attempt.id, it.index, { points: e.target.value })} />
                      </label>
                      <input placeholder="Comment for the candidate (optional)" style={{ flex: 1, minWidth: '180px' }}
                        value={cur.comment ?? saved?.comment ?? ''} onChange={(e) => setMark(attempt.id, it.index, { comment: e.target.value })} />
                    </div>
                  </div>
                )
              })}
              {attempt.reviewItems?.length > 0 && (
                <div style={{ marginTop: '10px', display: 'flex', gap: '10px', alignItems: 'center' }}>
                  <button className="btn btn--primary btn--sm" disabled={saving === attempt.id} onClick={() => saveReview(attempt)}>
                    {saving === attempt.id ? 'Saving…' : 'Save marks'}
                  </button>
                  <span style={{ fontSize: '0.8rem', color: 'var(--ink-muted)' }}>Review status: {attempt.reviewStatus}</span>
                </div>
              )}
            </div>
          ))}
        </div>
      </div>
    </>
  )
}