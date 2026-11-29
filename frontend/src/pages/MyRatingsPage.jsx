import { useEffect, useState } from 'react'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import StarRating from '../components/StarRating'
import { getMyRatings } from '../api/ratingApi'

export default function MyRatingsPage() {
  const [summary, setSummary] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getMyRatings().then((r) => setSummary(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '16px' }}>My Ratings</h2>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && summary && (
            <>
              <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
                {summary.totalRatings === 0 ? (
                  <p style={{ color: 'var(--ink-muted)', fontSize: '0.9rem' }}>No ratings yet.</p>
                ) : (
                  <div style={{ display: 'flex', alignItems: 'center', gap: '24px', flexWrap: 'wrap' }}>
                    <div style={{ textAlign: 'center' }}>
                      <div style={{ fontFamily: 'var(--font-display)', fontSize: '2.5rem', fontWeight: 700, lineHeight: 1 }}>{summary.averageScore.toFixed(1)}</div>
                      <div style={{ marginTop: '6px' }}><StarRating value={Math.round(summary.averageScore)} size="sm" /></div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)', marginTop: '4px' }}>{summary.totalRatings} rating{summary.totalRatings !== 1 ? 's' : ''}</div>
                    </div>
                    <div style={{ flex: 1, minWidth: '180px' }}>
                      {[5,4,3,2,1].map((star) => {
                        const count = summary.ratings.filter((r) => r.score === star).length
                        const pct = summary.totalRatings > 0 ? (count / summary.totalRatings) * 100 : 0
                        return (
                          <div key={star} style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '6px' }}>
                            <span style={{ fontSize: '0.75rem', color: 'var(--ink-muted)', width: '10px', textAlign: 'right' }}>{star}</span>
                            <span style={{ color: 'var(--accent)', fontSize: '0.8rem' }}>★</span>
                            <div style={{ flex: 1, height: '6px', background: 'var(--border)', borderRadius: 'var(--radius-pill)', overflow: 'hidden' }}>
                              <div style={{ width: `${pct}%`, height: '100%', background: 'var(--accent)', borderRadius: 'var(--radius-pill)' }} />
                            </div>
                            <span style={{ fontSize: '0.72rem', color: 'var(--ink-muted)', width: '20px' }}>{count}</span>
                          </div>
                        )
                      })}
                    </div>
                  </div>
                )}
              </div>

              {summary.ratings.map((rating) => (
                <div key={rating.id} className="card" style={{ padding: '16px', marginBottom: '8px' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '8px', marginBottom: '8px' }}>
                    <div>
                      <div style={{ fontWeight: 600, fontFamily: 'var(--font-display)', fontSize: '0.92rem' }}>{rating.listingTitle}</div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>{rating.reviewerName} · {rating.createdAt ? new Date(rating.createdAt).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : ''}</div>
                    </div>
                    <StarRating value={rating.score} size="sm" />
                  </div>
                  {rating.comment && <p style={{ fontSize: '0.875rem', lineHeight: 1.6, borderLeft: '3px solid var(--primary-soft)', paddingLeft: '10px' }}>"{rating.comment}"</p>}
                </div>
              ))}
            </>
          )}
        </div>
      </div>
    </>
  )
}