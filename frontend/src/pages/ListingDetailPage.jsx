import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getListing } from '../api/listingApi'
import { applyToListing, checkApplied } from '../api/applicationApi'
import { listCvVersions } from '../api/cvApi'
import { getExamForListing, getMyAttempt } from '../api/examApi'

const SECTOR_COLORS = {
  JOB:         { color: 'var(--primary)', bg: 'var(--primary-soft)' },
  INTERNSHIP:  { color: '#7a5200',        bg: '#FEF3DC' },
  FREELANCING: { color: '#5f3dc4',        bg: '#F3F0FF' },
}

export default function ListingDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [listing, setListing] = useState(null)
  const [alreadyApplied, setAlreadyApplied] = useState(false)
  const [exam, setExam] = useState(null)
  const [alreadyAttempted, setAlreadyAttempted] = useState(false)
  const [coverNote, setCoverNote] = useState('')
  const [cvVersions, setCvVersions] = useState([])
  const [cvVersionId, setCvVersionId] = useState('')
  const [applying, setApplying] = useState(false)
  const [success, setSuccess] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    Promise.all([getListing(id), checkApplied(id), getExamForListing(id)])
      .then(async ([lr, cr, er]) => {
        setListing(lr.data)
        setAlreadyApplied(cr.data.applied)
        const examData = er.data
        if (examData?.id) {
          setExam(examData)
          const ar = await getMyAttempt(examData.id).catch(() => null)
          if (ar?.data && ar.data.attempted !== false) setAlreadyAttempted(true)
        }
      })
      .catch(() => navigate('/listings'))
  }, [id])

  useEffect(() => {
    listCvVersions().then((r) => {
      setCvVersions(r.data)
      if (r.data.length > 0) setCvVersionId(r.data[0].id) // newest first, shown selected in the form below
    }).catch(() => {})
  }, [])

  const handleApply = async () => {
    setApplying(true); setError('')
    try {
      await applyToListing({ listingId: id, coverNote, cvVersionId: cvVersionId || undefined })
      setAlreadyApplied(true); setSuccess(true)
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to submit application.')
    } finally { setApplying(false) }
  }

  if (!listing) return <><Navbar /><div style={{ padding: '40px', textAlign: 'center', color: 'var(--ink-muted)' }}>Loading…</div></>

  const c = SECTOR_COLORS[listing.sector] || {}

  return (
    <>
      <Navbar />
      <div className="page-shell">
        <div className="page-shell__left"><ProfileSidebar /></div>

        {/* Main content */}
        <div>
          <button className="btn btn--ghost btn--sm" style={{ marginBottom: '12px' }} onClick={() => navigate('/listings')}>
            ← Back to listings
          </button>

          {/* Header card */}
          <div className="card" style={{ padding: '24px', marginBottom: '8px' }}>
            <div style={{ display: 'flex', gap: '16px', alignItems: 'flex-start' }}>
              <div style={{ width: '72px', height: '72px', borderRadius: '8px', background: c.bg, color: c.color, display: 'flex', alignItems: 'center', justifyContent: 'center', fontWeight: 800, fontSize: '1.5rem', flexShrink: 0, border: '1px solid var(--border)' }}>
                {listing.companyName?.[0] ?? '?'}
              </div>
              <div style={{ flex: 1 }}>
                <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '1.3rem', fontWeight: 700, lineHeight: 1.2 }}>{listing.title}</h1>
                <div style={{ fontSize: '0.9rem', color: 'var(--ink-muted)', marginTop: '4px' }}>{listing.companyName}</div>
                <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', marginTop: '10px', alignItems: 'center' }}>
                  <span className={`sector-pill sector-pill--${listing.sector}`}>{listing.sector}</span>
                  {listing.hasExam && <span className="exam-badge">📝 Assessment</span>}
                  {listing.status === 'CLOSED' && <span className="status-badge status-badge--CLOSED">Closed</span>}
                  {listing.requiredExperienceYears > 0 && (
                    <span className="skill-tag">{listing.requiredExperienceYears}+ yrs exp</span>
                  )}
                </div>
              </div>
            </div>

            {listing.status === 'OPEN' && (
              <div style={{ marginTop: '20px', display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                {!alreadyApplied ? (
                  <button className="btn btn--primary" onClick={() => document.getElementById('apply-card')?.scrollIntoView({ behavior: 'smooth' })}>
                    Apply now
                  </button>
                ) : (
                  <button className="btn btn--outline" disabled>✓ Applied</button>
                )}
                {exam && (
                  <button
                    className={`btn ${alreadyAttempted ? 'btn--ghost' : 'btn--outline'}`}
                    onClick={() => navigate(`/listings/${id}/exam`)}
                  >
                    {alreadyAttempted ? '✓ Assessment done' : '📝 Take Assessment'}
                  </button>
                )}
              </div>
            )}

            {success && <div className="success-banner" style={{ marginTop: '16px', marginBottom: 0 }}>✓ Application submitted! Track it under My Applications.</div>}
            {error && <p className="error-msg" style={{ marginTop: '12px' }}>{error}</p>}
          </div>

          {/* Details */}
          {listing.description && (
            <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
              <div className="card__title">About the role</div>
              <p style={{ fontSize: '0.9rem', lineHeight: 1.7, color: 'var(--ink)', whiteSpace: 'pre-line' }}>{listing.description}</p>
            </div>
          )}

          {(listing.requiredSkills?.length > 0 || listing.qualifications) && (
            <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
              <div className="card__title">Requirements</div>
              {listing.requiredSkills?.length > 0 && (
                <>
                  <div style={{ fontSize: '0.82rem', fontWeight: 600, color: 'var(--ink-muted)', marginBottom: '8px' }}>Skills</div>
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '6px', marginBottom: '16px' }}>
                    {listing.requiredSkills.map((s) => <span key={s} className="skill-tag">{s}</span>)}
                  </div>
                </>
              )}
              {listing.qualifications && (
                <>
                  <div style={{ fontSize: '0.82rem', fontWeight: 600, color: 'var(--ink-muted)', marginBottom: '4px' }}>Qualifications</div>
                  <p style={{ fontSize: '0.875rem', color: 'var(--ink)' }}>{listing.qualifications}</p>
                </>
              )}
            </div>
          )}

          {/* Cover note (expand when not applied) */}
          {listing.status === 'OPEN' && !alreadyApplied && !success && (
            <div className="card" id="apply-card" style={{ padding: '20px' }}>
              <div className="card__title">Choose your CV</div>
              {cvVersions.length > 0 ? (
                <div className="field" style={{ marginBottom: '12px' }}>
                  <select value={cvVersionId} onChange={(e) => setCvVersionId(e.target.value)}>
                    {cvVersions.map((v) => (
                      <option key={v.id} value={v.id}>
                        {`Version ${v.version} · ${v.label} · ${v.source === 'UPLOAD' ? 'uploaded file' : 'from profile'}`}
                      </option>
                    ))}
                  </select>
                  <span className="field-hint">The company sees exactly this version, even if you change your profile later. <a href="/cv">Manage CVs</a></span>
                </div>
              ) : (
                <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '12px' }}>
                  You have no saved CV yet, so a snapshot of your current profile will be submitted. <a href="/cv">Create or upload a CV</a>
                </p>
              )}
              <div className="card__title">Add a cover note</div>
              <div className="field" style={{ marginBottom: '12px' }}>
                <textarea value={coverNote} onChange={(e) => setCoverNote(e.target.value)}
                  placeholder="Tell the company why you're a great fit… (optional)"
                  style={{ minHeight: '100px' }} />
              </div>
              <button className="btn btn--primary" onClick={handleApply} disabled={applying}>
                {applying ? 'Submitting…' : 'Submit Application'}
              </button>
            </div>
          )}
        </div>

        {/* Right sidebar */}
        <div className="page-shell__right">
          <div className="card" style={{ padding: '16px' }}>
            <div className="card__title">Job details</div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '12px', fontSize: '0.85rem' }}>
              <div><span style={{ fontWeight: 600 }}>Track</span><br /><span style={{ color: 'var(--ink-muted)' }}>{listing.sector?.charAt(0) + listing.sector?.slice(1).toLowerCase()}</span></div>
              {listing.requiredExperienceYears > 0 && <div><span style={{ fontWeight: 600 }}>Min. Experience</span><br /><span style={{ color: 'var(--ink-muted)' }}>{listing.requiredExperienceYears} year{listing.requiredExperienceYears !== 1 ? 's' : ''}</span></div>}
              {exam && <div><span style={{ fontWeight: 600 }}>Assessment</span><br /><span style={{ color: 'var(--ink-muted)' }}>{exam.questionCount} question{exam.questionCount !== 1 ? 's' : ''}{exam.timeLimitMinutes > 0 ? ` · ${exam.timeLimitMinutes} min` : ''}</span></div>}
            </div>
          </div>
        </div>
      </div>
    </>
  )
}