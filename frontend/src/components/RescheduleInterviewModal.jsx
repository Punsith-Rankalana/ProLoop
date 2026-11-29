import { useState } from 'react'
import { rescheduleInterview } from '../api/interviewApi'

export default function RescheduleInterviewModal({ interview, onClose, onRescheduled }) {
  const current = interview.scheduledAt
    ? new Date(interview.scheduledAt).toISOString().slice(0, 16)
    : ''

  const [form, setForm] = useState({
    scheduledAt: current,
    durationMinutes: interview.durationMinutes || 45,
    meetingLink: interview.meetingLink || '',
    notes: interview.notes || '',
  })
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  const set = (field) => (e) => setForm((f) => ({ ...f, [field]: e.target.value }))

  const handleSubmit = async () => {
    if (!form.scheduledAt) { setError('Please pick a date and time.'); return }
    setSaving(true)
    setError('')
    try {
      const res = await rescheduleInterview(interview.id, {
        scheduledAt: new Date(form.scheduledAt).toISOString(),
        durationMinutes: Number(form.durationMinutes),
        meetingLink: form.meetingLink,
        notes: form.notes,
      })
      onRescheduled(res.data)
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to reschedule.')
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
        padding: '2rem', width: '100%', maxWidth: '440px',
        boxShadow: '0 8px 32px rgba(15,32,28,0.18)',
      }}>
        <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.15rem', fontWeight: 700, marginBottom: '0.25rem' }}>
          Reschedule Interview
        </h2>
        <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '1.5rem' }}>
          with <strong>{interview.seekerName}</strong>
        </p>

        <div className="field">
          <label>New Date &amp; Time</label>
          <input type="datetime-local" value={form.scheduledAt} onChange={set('scheduledAt')} />
        </div>

        <div className="field">
          <label>Duration (minutes)</label>
          <input type="number" min="15" max="180" value={form.durationMinutes} onChange={set('durationMinutes')} style={{ maxWidth: '120px' }} />
        </div>

        <div className="field">
          <label>Meeting Link</label>
          <input value={form.meetingLink} onChange={set('meetingLink')} placeholder="https://meet.google.com/…" />
        </div>

        <div className="field">
          <label>Notes</label>
          <textarea value={form.notes} onChange={set('notes')} />
        </div>

        {error && <p className="error-msg">{error}</p>}

        <div style={{ display: 'flex', gap: '0.75rem', justifyContent: 'flex-end', marginTop: '0.5rem' }}>
          <button className="btn btn--ghost" onClick={onClose} disabled={saving}>Cancel</button>
          <button className="btn btn--primary" onClick={handleSubmit} disabled={saving}>
            {saving ? 'Saving…' : 'Save Changes'}
          </button>
        </div>
      </div>
    </div>
  )
}
