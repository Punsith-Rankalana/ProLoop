import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { duplicateExamToDraft, getExamPreview } from '../api/examApi'
import { getMyListings } from '../api/listingApi'

export default function ExamPreviewPage() {
  const { listingId } = useParams()
  const navigate = useNavigate()
  const [exam, setExam] = useState(null)
  const [copyOpen, setCopyOpen] = useState(false)
  const [targets, setTargets] = useState([])       // this company's vacancies that can receive a copy
  const [targetId, setTargetId] = useState('')
  const [copying, setCopying] = useState(false)
  const [copyError, setCopyError] = useState('')
  const [loading, setLoading] = useState(true)
  const [noExam, setNoExam] = useState(false)

  useEffect(() => {
    getExamPreview(listingId)
      .then((res) => {
        if (res.data?.hasExam === false || !res.data?.id) setNoExam(true)
        else setExam(res.data)
      })
      .catch(() => setNoExam(true))
      .finally(() => setLoading(false))
  }, [listingId])

  // Only this company's OPEN vacancies that have not passed their closing time can receive a copy.
  const openCopy = () => {
    setCopyOpen(true); setCopyError('')
    getMyListings().then((r) => {
      const now = Date.now()
      const eligible = r.data.filter((l) => l.status === 'OPEN' && (!l.closesAt || new Date(l.closesAt).getTime() > now))
      setTargets(eligible)
      setTargetId((cur) => cur || eligible.find((l) => l.id !== listingId)?.id || eligible[0]?.id || '')
    }).catch(() => setCopyError('Could not load your vacancies.'))
  }

  const confirmCopy = async () => {
    if (!targetId) return
    setCopying(true); setCopyError('')
    try {
      const r = await duplicateExamToDraft(exam.id, targetId)
      // open the draft on the DESTINATION vacancy's exam page; it must be edited and approved there before it can be assigned
      navigate(`/listings/${r.data.listingId}/exam/generate?draft=${r.data.id}`)
    } catch (e) {
      setCopyError(e.response?.data?.message || 'Could not copy the exam.')
    } finally { setCopying(false) }
  }

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <button className="btn btn--ghost btn--sm" style={{ marginBottom: '12px' }} onClick={() => navigate(`/listings/${listingId}/applications`)}>
            ← Back to listing
          </button>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading exam…</p>}

          {noExam && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)', marginBottom: '16px' }}>No exam created for this listing yet.</p>
              <div style={{ display: 'flex', gap: '10px', justifyContent: 'center' }}>
                <button className="btn btn--primary" onClick={() => navigate(`/listings/${listingId}/exam/generate`)}>Generate with AI</button>
                <button className="btn btn--outline" onClick={() => navigate(`/listings/${listingId}/exam/build`)}>Build by hand</button>
              </div>
            </div>
          )}

          {exam && (
            <>
              <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>{exam.title}</h2>
              <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '12px' }}>
                Version {exam.version} · {exam.questionCount} question{exam.questionCount !== 1 ? 's' : ''} · {exam.totalPoints} points{exam.timeLimitMinutes > 0 && ` · ${exam.timeLimitMinutes} min`}
                {exam.source === 'AI_GENERATED' && ' · written with AI and approved by you'}
              </p>

              <div className="info-banner">👁 Preview mode — correct answers are visible only to you, highlighted in green.</div>

              {exam.questions.map((q, qi) => (
                <div className="card" key={qi} style={{ padding: '16px', marginBottom: '8px' }}>
                  <div style={{ fontWeight: 600, marginBottom: '10px', lineHeight: 1.4 }}>
                    <span style={{ color: 'var(--ink-light)', fontFamily: 'var(--font-mono)', fontSize: '0.75rem', marginRight: '8px' }}>Q{qi + 1}</span>
                    {q.text}
                  </div>
                  {q.type === 'OPEN_ENDED' && (
                    <div style={{ fontSize: '0.85rem' }}>
                      <div style={{ color: 'var(--ink-muted)', marginBottom: '4px' }}>Written answer · {q.points} points</div>
                      <b>Marking rubric</b>
                      <ul style={{ margin: '2px 0 6px 18px', padding: 0 }}>{q.rubric?.map((r, i) => <li key={i}>{r.criterion} ({r.points})</li>)}</ul>
                      {q.answerKey && <p><b>Answer key:</b> {q.answerKey}</p>}
                    </div>
                  )}
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
                    {(q.options || []).map((opt, oi) => {
                      const isCorrect = oi === q.correctOptionIndex
                      return (
                        <div key={oi} style={{ display: 'flex', alignItems: 'center', gap: '8px', padding: '8px 12px', borderRadius: 'var(--radius-sm)', border: `2px solid ${isCorrect ? 'var(--success)' : 'var(--border)'}`, background: isCorrect ? 'var(--success-soft)' : 'var(--bg)' }}>
                          <span style={{ fontFamily: 'var(--font-mono)', fontSize: '0.75rem', fontWeight: 700, color: isCorrect ? 'var(--success)' : 'var(--ink-muted)', minWidth: '18px' }}>{String.fromCharCode(65 + oi)}.</span>
                          <span style={{ fontSize: '0.88rem', color: isCorrect ? 'var(--success)' : 'var(--ink)', fontWeight: isCorrect ? 600 : 400, flex: 1 }}>{opt}</span>
                          {isCorrect && <span style={{ fontSize: '0.7rem', fontFamily: 'var(--font-mono)', fontWeight: 700, color: 'var(--success)', background: '#c5e8d3', borderRadius: 'var(--radius-pill)', padding: '2px 8px' }}>✓ CORRECT</span>}
                        </div>
                      )
                    })}
                  </div>
                </div>
              ))}

              <div style={{ display: 'flex', gap: '10px', marginTop: '16px', justifyContent: 'flex-end' }}>
                <button className="btn btn--ghost" onClick={openCopy}>Copy to another vacancy</button>
                <button className="btn btn--ghost" onClick={() => navigate(`/listings/${listingId}/exam/generate`)}>Generate with AI</button>
                <button className="btn btn--ghost" onClick={() => navigate(`/listings/${listingId}/exam/build`)}>Build by hand</button>
                    {copyError && <p className="error-msg">{copyError}</p>}
                    <div style={{ display: 'flex', gap: '8px', marginTop: '8px' }}>
                      <button className="btn btn--primary btn--sm" disabled={copying || !targetId} onClick={confirmCopy}>{copying ? 'Copying…' : 'Create draft'}</button>
                      <button className="btn btn--ghost btn--sm" onClick={() => setCopyOpen(false)}>Cancel</button>
                    </div>
                  </div>
                )}
                <button className="btn btn--primary" onClick={() => navigate(`/listings/${listingId}/exam/attempts`)}>View Results</button>
              </div>

                {copyOpen && (
                  <div className="card" style={{ padding: '12px', marginTop: '10px' }}>
                    <b style={{ fontSize: '0.9rem' }}>Copy this exam (version {exam.version}) to</b>
                    <p style={{ fontSize: '0.8rem', color: 'var(--ink-muted)', margin: '2px 0 8px' }}>
                      Questions, points, answer keys and rubrics are copied into a new draft. This exam and anything already assigned stay as they are.
                      You must edit and approve the draft for that vacancy before assigning it.
                    </p>
                    {targets.length === 0 ? <p style={{ fontSize: '0.85rem' }}>You have no open vacancies to copy to.</p> : (
                      <select value={targetId} onChange={(e) => setTargetId(e.target.value)} style={{ minWidth: '260px' }}>
                        {targets.map((l) => <option key={l.id} value={l.id}>{l.title}{l.id === listingId ? ' (this vacancy, as a new version)' : ''}</option>)}
                      </select>
                    )}
            </>
          )}
        </div>
      </div>
    </>
  )
}