import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import ScheduleInterviewModal from '../components/ScheduleInterviewModal'
import { getListing } from '../api/listingApi'
import { getListingApplications, updateApplicationStatus, getApplicationEvidence, refreshApplicationAnalysis } from '../api/applicationApi'
import { openCv } from '../api/cvApi'
import { getExamAssignments, assignExam } from '../api/examApi'

const STATUS_TEXT = {
  PENDING_CV: 'Reading CV…', PENDING_REFRESH: 'Recalculating…', LEGACY: 'profile-based', NEEDS_REVIEW: 'needs review',
}

function EvidencePanel({ data, onRefresh }) {
  if (!data) return <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)' }}>Loading evidence…</p>
  const rows = (required) => data.requirements.filter((r) => r.required === required)
  const Row = ({ r }) => (
    <li style={{ marginBottom: '4px' }}>
      <b style={{ color: r.status === 'SUPPORTED' ? '#1a7f4b' : '#7a5200' }}>{r.label}</b>{' '}
      {r.status === 'SUPPORTED'
        ? <span style={{ color: 'var(--ink-muted)' }}>({r.source === 'skills' ? 'listed' : r.source}) “{r.excerpt}”</span>
        : <span style={{ color: 'var(--ink-muted)' }}>not shown on the CV</span>}
    </li>
  )
  return (
    <div style={{ margin: '8px 0 12px', padding: '12px', background: 'var(--surface-2, #f7f7f8)', borderRadius: '8px', fontSize: '0.85rem' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', gap: '8px', flexWrap: 'wrap' }}>
        <b>{data.percent != null ? `${data.percent}% criteria match` : 'No percentage available'}
          {data.cvVersionNumber != null && ` · CV version ${data.cvVersionNumber} (${data.cvSource === 'UPLOAD' ? 'uploaded' : 'from profile'})`}</b>
        <button className="btn btn--ghost btn--sm" onClick={onRefresh}>Recalculate</button>
      </div>
      {data.message && <p style={{ color: '#7a5200', margin: '6px 0' }}>{data.message}</p>}
      {data.scoreStatus === 'PENDING_REFRESH' && (
        <p style={{ color: '#7a5200', margin: '6px 0' }}>Calculated for an earlier version of this vacancy (v{data.analysisCriteriaVersion}; now v{data.listingCriteriaVersion}). Do not compare it with the other scores.</p>
      )}
      {data.reviewReasons?.length > 0 && (
        <div style={{ margin: '6px 0' }}>
          <b style={{ color: '#7a5200' }}>Needs review</b>
          <ul style={{ margin: '2px 0 0 18px', padding: 0 }}>{data.reviewReasons.map((x) => <li key={x}>{x}</li>)}</ul>
        </div>
      )}
      {rows(true).length > 0 && <><b>Required</b><ul style={{ margin: '2px 0 8px 18px', padding: 0 }}>{rows(true).map((r) => <Row key={r.label} r={r} />)}</ul></>}
      {data.notes?.map((n) => <p key={n} style={{ color: 'var(--ink-muted)' }}>{n}</p>)}
      {rows(false).length > 0 && <><b>Preferred</b><ul style={{ margin: '2px 0 8px 18px', padding: 0 }}>{rows(false).map((r) => <Row key={r.label} r={r} />)}</ul></>}
      {data.experience && data.experience.requiredMonths > 0 && (
        <p><b>Relevant experience:</b> {Math.round(data.experience.relevantMonths / 12 * 10) / 10} years found across {data.experience.relevantEntries} role(s), the vacancy asks for {data.experience.requiredMonths / 12}.
          {data.experience.status === 'UNVERIFIED' && ' It could not be verified from the CV.'}
          {data.experience.status === 'MET_BY_PROJECTS' && ' Entry-level role: relevant projects or coursework were found.'}</p>
      )}
      <p style={{ color: 'var(--ink-muted)', margin: 0 }}>This compares the CV with the vacancy's requirements only. You decide who to shortlist.</p>
    </div>
  )
}

export default function ListingApplicationsPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [listing, setListing] = useState(null)
  const [applications, setApplications] = useState([])
  const [loading, setLoading] = useState(true)
  const [updating, setUpdating] = useState(null)
  const [scheduling, setScheduling] = useState(null)
  const [pageInfo, setPageInfo] = useState({ page: 0, hasMore: false, total: 0 })
  const [loadingMore, setLoadingMore] = useState(false)
  const [assignments, setAssignments] = useState({}) // applicationId -> assignment
  const [notice, setNotice] = useState('')
  const [evidenceOpen, setEvidenceOpen] = useState(null)
  const [evidence, setEvidence] = useState({})

  useEffect(() => {
    Promise.all([getListing(id), getListingApplications(id, { page: 0, size: 20 })])
      .then(([lr, ar]) => {
        setListing(lr.data)
        setApplications(ar.data.items)
        setPageInfo({ page: ar.data.page, hasMore: ar.data.hasMore, total: ar.data.totalItems })
      })
      .catch(() => {})
      .finally(() => setLoading(false))
    getExamAssignments(id)
      .then((r) => setAssignments(Object.fromEntries(r.data.filter((a) => a.applicationId).map((a) => [a.applicationId, a]))))
      .catch(() => {})
  }, [id])

  const loadMore = async () => {
    setLoadingMore(true)
    try {
      const res = await getListingApplications(id, { page: pageInfo.page + 1, size: 20 })
      setApplications((prev) => [...prev, ...res.data.items.filter((n) => !prev.some((p) => p.id === n.id))])
      setPageInfo({ page: res.data.page, hasMore: res.data.hasMore, total: res.data.totalItems })
    } catch {} finally { setLoadingMore(false) }
  }

  const toggleEvidence = async (app) => {
    if (evidenceOpen === app.id) { setEvidenceOpen(null); return }
    setEvidenceOpen(app.id)
    try { const r = await getApplicationEvidence(app.id); setEvidence((e) => ({ ...e, [app.id]: r.data })) }
    catch { setNotice('Could not load the evidence.') }
  }

  const recalc = async (app) => {
    try { const r = await refreshApplicationAnalysis(app.id); setEvidence((e) => ({ ...e, [app.id]: r.data })) }
    catch { setNotice('Could not recalculate.') }
  }

  const handleAssign = async (app) => {
    setNotice('')
    try {
      const res = await assignExam(id, [app.id])
      const done = res.data.assigned[0]
      if (done) {
        setAssignments((prev) => ({ ...prev, [app.id]: done }))
        setNotice(`Assessment assigned to ${app.seekerName}.`)
      } else {
        setNotice(res.data.skipped[0]?.reason || 'Could not assign the assessment.')
      }
    } catch { setNotice('Could not assign the assessment.') }
  }

  const handleStatus = async (appId, status) => {
    setUpdating(appId)
    try {
      const res = await updateApplicationStatus(appId, status)
      setApplications((prev) => prev.map((a) => a.id === appId ? res.data : a))
    } catch {} finally { setUpdating(null) }
  }

  return (
    <>
      <Navbar />
      {scheduling && (
        <ScheduleInterviewModal
          applicationId={scheduling.applicationId}
          seekerName={scheduling.seekerName}
          onClose={() => setScheduling(null)}
          onScheduled={() => setScheduling(null)}
        />
      )}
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
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '16px' }}>
            {pageInfo.total} applicant{pageInfo.total !== 1 ? 's' : ''}
          </p>

          {/* Tabs */}
          <div style={{ display: 'flex', gap: '4px', marginBottom: '16px', borderBottom: '1px solid var(--border)' }}>
            {[{ label: 'Applications', path: `/listings/${id}/applications` }, { label: 'Ranked Applicants', path: `/listings/${id}/matches` }].map((tab) => {
              const active = window.location.pathname === tab.path
              return (
                <button key={tab.label} onClick={() => navigate(tab.path)}
                  style={{ background: 'none', border: 'none', cursor: 'pointer', padding: '8px 4px', marginRight: '20px', fontWeight: active ? 700 : 400, fontSize: '0.9rem', color: active ? 'var(--primary)' : 'var(--ink-muted)', borderBottom: active ? '2px solid var(--primary)' : '2px solid transparent' }}>
                  {tab.label}
                </button>
              )
            })}
          </div>

          {notice && <div className="success-banner">{notice}</div>}
          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && applications.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)' }}>No applications yet.</p>
            </div>
          )}

          {applications.map((app) => (
            <div key={app.id} className="feed-card" style={{ cursor: 'default', marginBottom: '8px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '10px', gap: '8px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <div style={{ width: '40px', height: '40px', borderRadius: '50%', background: 'var(--primary-soft)', color: 'var(--primary)', fontWeight: 700, display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                    {app.seekerName?.[0]?.toUpperCase() ?? '?'}
                  </div>
                  <div>
                    <div style={{ fontWeight: 600, fontFamily: 'var(--font-display)' }}>{app.seekerName}</div>
                    <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                      {app.yearsOfExperience > 0 ? `${app.yearsOfExperience} yr${app.yearsOfExperience !== 1 ? 's' : ''} exp` : 'Entry level'}
                    </div>
                  </div>
                </div>
                <span className={`status-badge status-badge--${app.status}`}>{app.status}</span>
              </div>

              {app.currentMatchScore == null && (
                <p style={{ fontSize: '0.82rem', color: '#7a5200', margin: '0 0 10px' }}>
                  <b>{app.scoreStatus === 'PENDING_CV' ? 'Reading CV…' : app.scoreStatus === 'PENDING_REFRESH' ? 'Recalculating…' : 'Older profile-based score'}</b>
                  {' · '}{app.scoreStatus === 'PENDING_CV' ? 'No percentage until the CV has been read.'
                    : app.scoreStatus === 'PENDING_REFRESH' ? 'The vacancy changed, so the old percentage is not shown.'
                    : 'Scored before submitted CVs were recorded; not comparable.'}
                  {app.olderScore != null && <span style={{ color: 'var(--ink-muted)' }}> Older score {app.olderScore}%.</span>}
                  {!app.cvUrl && app.scoreStatus === 'LEGACY' && <span style={{ color: 'var(--ink-muted)' }}> No submitted CV on record.</span>}
                </p>
              )}
              <div className="score-bar" style={{ marginBottom: '10px', display: app.currentMatchScore == null ? 'none' : undefined }}>
                <div className="score-bar__track">
                  <div className="score-bar__fill" style={{ width: `${app.currentMatchScore ?? 0}%`, background: app.currentMatchScore >= 70 ? 'var(--success)' : app.currentMatchScore >= 40 ? 'var(--accent)' : 'var(--ink-muted)' }} />
                </div>
                <span className="score-bar__label" style={{ color: app.currentMatchScore >= 70 ? 'var(--success)' : app.currentMatchScore >= 40 ? 'var(--accent)' : 'var(--ink-muted)' }}>{app.currentMatchScore}%{app.scoreStatus === 'NEEDS_REVIEW' ? ' · needs review' : ''}</span>
              </div>

              {evidenceOpen === app.id && <EvidencePanel data={evidence[app.id]} onRefresh={() => recalc(app)} />}

              {app.matchedSkills?.length > 0 && (
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', marginBottom: '10px' }}>
                  {app.matchedSkills.map((s) => <span key={s} className="skill-tag skill-tag--match">{s}</span>)}
                </div>
              )}

              {app.coverNote && (
                <p style={{ fontSize: '0.82rem', color: 'var(--ink-muted)', fontStyle: 'italic', borderLeft: '3px solid var(--border)', paddingLeft: '10px', marginBottom: '10px' }}>
                  "{app.coverNote.length > 180 ? app.coverNote.slice(0, 180) + '…' : app.coverNote}"
                </p>
              )}

              <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap', borderTop: '1px solid var(--border-light)', paddingTop: '10px' }}>
                {app.status !== 'SHORTLISTED' && (
                  <button className="btn btn--primary btn--sm" onClick={() => handleStatus(app.id, 'SHORTLISTED')} disabled={updating === app.id}>Shortlist</button>
                )}
                {app.status === 'SHORTLISTED' && (
                  <button className="btn btn--primary btn--sm" onClick={() => setScheduling({ applicationId: app.id, seekerName: app.seekerName })}>Schedule Interview</button>
                )}
                {app.status !== 'REJECTED' && (
                  <button className="btn btn--danger btn--sm" onClick={() => handleStatus(app.id, 'REJECTED')} disabled={updating === app.id}>Reject</button>
                )}
                {app.githubLink && <a href={app.githubLink} target="_blank" rel="noreferrer" className="btn btn--ghost btn--sm">GitHub ↗</a>}
                {app.status === 'SHORTLISTED' && listing?.hasExam && (assignments[app.id]
                  ? <span className="exam-badge">📝 {assignments[app.id].status === 'SUBMITTED' ? 'Exam submitted' : 'Exam assigned'}</span>
                  : <button className="btn btn--outline btn--sm" onClick={() => handleAssign(app)}>Assign exam</button>)}
                <button className="btn btn--outline btn--sm" onClick={() => toggleEvidence(app)}>{evidenceOpen === app.id ? 'Hide evidence' : 'View evidence'}</button>
                {app.cvUrl && <button className="btn btn--ghost btn--sm" onClick={() => openCv(app.cvUrl).catch(() => setNotice('Could not open the CV.'))}>CV ↗</button>}
              </div>
            </div>
          ))}

          {pageInfo.hasMore && (
            <button className="btn btn--outline" style={{ marginTop: '8px' }} onClick={loadMore} disabled={loadingMore}>
              {loadingMore ? 'Loading…' : 'Load more applicants'}
            </button>
          )}
        </div>
      </div>
    </>
  )
}