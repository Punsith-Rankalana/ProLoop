import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import InterviewCard from '../components/InterviewCard'
import { getMyInterviews, cancelInterview } from '../api/interviewApi'

export default function MyInterviewsPage() {
  const navigate = useNavigate()
  const [interviews, setInterviews] = useState([])
  const [loading, setLoading] = useState(true)
  const [cancelling, setCancelling] = useState(null)

  useEffect(() => {
    getMyInterviews().then((r) => setInterviews(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  const handleCancel = async (id) => {
    if (!window.confirm('Cancel this interview?')) return
    setCancelling(id)
    try {
      const res = await cancelInterview(id)
      setInterviews((prev) => prev.map((i) => i.id === id ? res.data : i))
    } catch {} finally { setCancelling(null) }
  }

  const upcoming = interviews.filter((i) => i.status === 'SCHEDULED')
  const past = interviews.filter((i) => i.status !== 'SCHEDULED')

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '16px' }}>My Interviews</h2>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && interviews.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)', marginBottom: '16px' }}>No interviews yet.</p>
              <button className="btn btn--primary" onClick={() => navigate('/listings')}>Browse listings</button>
            </div>
          )}

          {upcoming.length > 0 && (
            <>
              <h3 style={{ fontSize: '0.85rem', fontWeight: 700, color: 'var(--ink-muted)', textTransform: 'uppercase', letterSpacing: '0.04em', marginTop: '8px', marginBottom: '8px' }}>Upcoming</h3>
              {upcoming.map((interview) => (
                <InterviewCard key={interview.id} interview={interview} actions={
                  <button className="btn btn--danger btn--sm" onClick={() => handleCancel(interview.id)} disabled={cancelling === interview.id}>
                    {cancelling === interview.id ? 'Cancelling…' : 'Cancel'}
                  </button>
                } />
              ))}
            </>
          )}

          {past.length > 0 && (
            <>
              <h3 style={{ fontSize: '0.85rem', fontWeight: 700, color: 'var(--ink-muted)', textTransform: 'uppercase', letterSpacing: '0.04em', marginTop: '24px', marginBottom: '8px' }}>Past</h3>
              {past.map((interview) => <InterviewCard key={interview.id} interview={interview} />)}
            </>
          )}
        </div>
      </div>
    </>
  )
}