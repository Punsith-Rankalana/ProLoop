import { useState } from 'react'
import StarRating from './StarRating'
import { rateSeeker } from '../api/ratingApi'

export default function RateApplicantModal({ interview, onClose, onRated }) {
  const [score, setScore] = useState(0)
  const [comment, setComment] = useState('')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  const handleSubmit = async () => {
    if (score === 0) { setError('Please select a star rating.'); return }
    setSaving(true)
    setError('')
    try {
      const res = await rateSeeker({ interviewId: interview.id, score, comment })
      onRated(res.data)
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to submit rating.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div style={{
      position: 'fixed', inset: 0, background: 'rgba(21,32,28,0.45)',
      display: 'flex', alignItems: 'center', justifyContent: 'center',
      zIndex: 200, padding: '1rem',
    }}>
      <div style={{
        background: 'var(--surface)', borderRadius: 'var(--radius-lg)',
        padding: '2rem', width: '100%', maxWidth: '420px',
        boxShadow: '0 8px 32px rgba(15,32,28,0.18)',
      }}>
        <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.15rem', fontWeight: 700, marginBottom: '0.25rem' }}>
          Rate Candidate
        </h2>
        <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '1.5rem' }}>
          <strong>{interview.seekerName}</strong> · {interview.listingTitle}
        </p>

        <div style={{ marginBottom: '1.25rem' }}>
          <label style={{ display: 'block', fontSize: '0.8rem', fontWeight: 600, marginBottom: '0.5rem' }}>
            Overall rating
          </label>
          <StarRating value={score} onChange={setScore} />
          {score > 0 && (
            <p style={{ fontSize: '0.78rem', color: 'var(--ink-muted)', marginTop: '0.35rem' }}>
              {['', 'Poor', 'Below average', 'Good', 'Very good', 'Excellent'][score]}
            </p>
          )}
        </div>

        <div className="field">
          <label>Written feedback (optional)</label>
          <textarea
            value={comment}
            onChange={(e) => setComment(e.target.value)}
            placeholder="How did the interview go? Any standout strengths or areas to improve?"
            style={{ minHeight: '90px' }}
          />
        </div>

        {error && <p className="error-msg">{error}</p>}

        <div style={{ display: 'flex', gap: '0.75rem', justifyContent: 'flex-end', marginTop: '0.5rem' }}>
          <button className="btn btn--ghost" onClick={onClose} disabled={saving}>Cancel</button>
          <button className="btn btn--primary" onClick={handleSubmit} disabled={saving || score === 0}>
            {saving ? 'Submitting…' : 'Submit Rating'}
          </button>
        </div>
      </div>
    </div>
  )
}
