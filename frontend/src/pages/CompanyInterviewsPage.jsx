import { useEffect, useState } from 'react'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import InterviewCard from '../components/InterviewCard'
import RescheduleInterviewModal from '../components/RescheduleInterviewModal'
import RateApplicantModal from '../components/RateApplicantModal'
import { getCompanyInterviews, cancelInterview, completeInterview } from '../api/interviewApi'

export default function CompanyInterviewsPage() {
  const [interviews, setInterviews] = useState([])
  const [loading, setLoading] = useState(true)
  const [rescheduling, setRescheduling] = useState(null)
  const [rating, setRating] = useState(null)
  const [rated, setRated] = useState(new Set())
  const [acting, setActing] = useState(null)

  useEffect(() => {
    getCompanyInterviews().then((r) => setInterviews(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  const update = (updated) => setInterviews((prev) => prev.map((i) => i.id === updated.id ? updated : i))

  const handleComplete = async (id) => {
    setActing(id)
    try { update((await completeInterview(id)).data) } catch {} finally { setActing(null) }
  }
  const handleCancel = async (id) => {
    if (!window.confirm('Cancel this interview?')) return
    setActing(id)
    try { update((await cancelInterview(id)).data) } catch {} finally { setActing(null) }
  }
  const handleRated = (ratingData) => { setRated((prev) => new Set([...prev, ratingData.interviewId])); setRating(null) }

  const upcoming = interviews.filter((i) => i.status === 'SCHEDULED')
  const past = interviews.filter((i) => i.status !== 'SCHEDULED')

  return (
    <>
      <Navbar />
      {rescheduling && <RescheduleInterviewModal interview={rescheduling} onClose={() => setRescheduling(null)} onRescheduled={(u) => { update(u); setRescheduling(null) }} />}
      {rating && <RateApplicantModal interview={rating} onClose={() => setRating(null)} onRated={handleRated} />}
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '16px' }}>Interviews</h2>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && interviews.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)' }}>No interviews scheduled yet.</p>
            </div>
          )}

          {upcoming.length > 0 && (
            <>
              <h3 style={{ fontSize: '0.85rem', fontWeight: 700, color: 'var(--ink-muted)', textTransform: 'uppercase', letterSpacing: '0.04em', marginTop: '8px', marginBottom: '8px' }}>Upcoming ({upcoming.length})</h3>
              {upcoming.map((interview) => (
                <InterviewCard key={interview.id} interview={interview} actions={
                  <>
                    <button className="btn btn--primary btn--sm" onClick={() => handleComplete(interview.id)} disabled={acting === interview.id}>Mark Completed</button>
                    <button className="btn btn--ghost btn--sm" onClick={() => setRescheduling(interview)}>Reschedule</button>
                    <button className="btn btn--danger btn--sm" onClick={() => handleCancel(interview.id)} disabled={acting === interview.id}>Cancel</button>
                  </>
                } />
              ))}
            </>
          )}

          {past.length > 0 && (
            <>
              <h3 style={{ fontSize: '0.85rem', fontWeight: 700, color: 'var(--ink-muted)', textTransform: 'uppercase', letterSpacing: '0.04em', marginTop: '24px', marginBottom: '8px' }}>Past ({past.length})</h3>
              {past.map((interview) => (
                <InterviewCard key={interview.id} interview={interview} actions={
                  interview.status === 'COMPLETED' && !rated.has(interview.id) ? (
                    <button className="btn btn--ghost btn--sm" onClick={() => setRating(interview)}>★ Rate Candidate</button>
                  ) : interview.status === 'COMPLETED' && rated.has(interview.id) ? (
                    <span style={{ fontSize: '0.8rem', color: 'var(--success)', fontWeight: 600 }}>✓ Rating submitted</span>
                  ) : null
                } />
              ))}
            </>
          )}
        </div>
      </div>
    </>
  )
}