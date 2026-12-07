import { useEffect, useState, useRef } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import { getExamForListing, submitAttempt, getMyAttempt } from '../api/examApi'

export default function TakeExamPage() {
  const { listingId } = useParams()
  const navigate = useNavigate()

  const [exam, setExam] = useState(null)
  const [answers, setAnswers] = useState([])
  const [texts, setTexts] = useState([])
  const [submitted, setSubmitted] = useState(false)
  const [existing, setExisting] = useState(null)
  const [result, setResult] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)
  const [timeLeft, setTimeLeft] = useState(null)
  const timerRef = useRef(null)

  useEffect(() => {
    getExamForListing(listingId)
      .then(async (res) => {
        if (res.data?.hasExam === false || !res.data?.id) { navigate(`/listings/${listingId}`); return }
        const examData = res.data
        setExam(examData)
        setAnswers(new Array(examData.questions.length).fill(null))
        setTexts(new Array(examData.questions.length).fill(''))
        const attemptRes = await getMyAttempt(examData.id).catch(() => null)
        if (attemptRes?.data && attemptRes.data.attempted !== false) {
          setExisting(attemptRes.data); setSubmitted(true); setResult(attemptRes.data)
        }
        if (examData.timeLimitMinutes > 0) setTimeLeft(examData.timeLimitMinutes * 60)
      })
      .catch(() => navigate(`/listings/${listingId}`))
      .finally(() => setLoading(false))
  }, [listingId])

  useEffect(() => {
    if (timeLeft === null || submitted) return
    if (timeLeft <= 0) { handleSubmit(); return }
    timerRef.current = setInterval(() => setTimeLeft((t) => t - 1), 1000)
    return () => clearInterval(timerRef.current)
  }, [timeLeft, submitted])

  const formatTime = (s) => `${Math.floor(s/60).toString().padStart(2,'0')}:${(s%60).toString().padStart(2,'0')}`

  const handleSubmit = async () => {
    clearInterval(timerRef.current)
    setSubmitting(true); setError('')
    try {
      const res = await submitAttempt(exam.id, answers.map((a) => a ?? 0), texts)
      setResult(res.data); setSubmitted(true)
    } catch (e) { setError(e.response?.data?.message || 'Failed to submit.') }
    finally { setSubmitting(false) }
  }

  const isOpen = (q) => q.type === 'OPEN_ENDED'
  const answeredCount = (exam?.questions || []).filter((q, i) => (isOpen(q) ? (texts[i] || '').trim() !== '' : answers[i] !== null)).length

  if (loading) return <><Navbar /><div style={{ padding: '40px', textAlign: 'center', color: 'var(--ink-muted)' }}>Loading exam…</div></>

  if (submitted && result) {
    const color = result.score >= 70 ? 'var(--success)' : result.score >= 40 ? 'var(--accent)' : 'var(--danger)'
    return (
      <>
        <Navbar />
        <div className="page-shell page-shell--full">
          <div className="card" style={{ padding: '40px 24px', textAlign: 'center' }}>
            <div style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700 }}>{existing ? 'Your previous result' : 'Exam submitted!'}</div>
            <div style={{ color: 'var(--ink-muted)', fontSize: '0.85rem', marginTop: '4px' }}>{exam?.title}</div>
            <div style={{ fontFamily: 'var(--font-display)', fontSize: '3rem', fontWeight: 700, color, margin: '20px 0 6px' }}>{result.score}%</div>
            <div style={{ color: 'var(--ink-muted)', fontSize: '0.9rem' }}>{result.correctCount} multiple-choice correct</div>
            {result.reviewStatus && result.reviewStatus !== 'NONE' && result.reviewStatus !== 'REVIEWED' && (
              <div style={{ marginTop: '10px', color: '#7a5200', fontSize: '0.85rem' }}>
                This score is provisional. Your written answers have not been marked yet, and they count as zero until they are.
              </div>
            )}
            {result.reviewStatus === 'REVIEWED' && result.manualScores?.some((m) => m.comment) && (
              <div style={{ marginTop: '10px', fontSize: '0.85rem', textAlign: 'left' }}>
                {result.manualScores.filter((m) => m.comment).map((m) => <p key={m.questionIndex}><b>Question {m.questionIndex + 1}:</b> {m.comment}</p>)}
              </div>
            )}
            <div style={{ marginTop: '20px', fontSize: '0.85rem', color: 'var(--ink-muted)' }}>
              {result.score >= 70 ? '🎉 Great work — visible to the company alongside your application.' : result.score >= 40 ? '💪 Decent score, visible with your application.' : '📚 Keep practising. The company can still review your application.'}
            </div>
          </div>
          <div style={{ display: 'flex', justifyContent: 'center', marginTop: '16px' }}>
            <button className="btn btn--ghost" onClick={() => navigate(`/listings/${listingId}`)}>Back to listing</button>
          </div>
        </div>
      </>
    )
  }

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--full">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '12px', marginBottom: '16px' }}>
          <div>
            <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.15rem', fontWeight: 700 }}>{exam?.title}</h2>
            <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)' }}>{exam?.questions.length} questions{exam?.timeLimitMinutes > 0 && ` · ${exam.timeLimitMinutes} min time limit`}</p>
          </div>
          {timeLeft !== null && (
            <div style={{ fontFamily: 'var(--font-mono)', fontSize: '1.2rem', fontWeight: 700, color: timeLeft < 60 ? 'var(--danger)' : 'var(--primary)', background: timeLeft < 60 ? '#fdf0ef' : 'var(--primary-soft)', padding: '6px 14px', borderRadius: 'var(--radius-md)' }}>
              {formatTime(timeLeft)}
            </div>
          )}
        </div>

        {exam?.questions.map((q, qi) => (
          <div className="card" key={qi} style={{ padding: '16px', marginBottom: '8px' }}>
            <div style={{ fontWeight: 600, marginBottom: '12px', lineHeight: 1.4 }}>
              <span style={{ color: 'var(--ink-light)', fontFamily: 'var(--font-mono)', fontSize: '0.75rem', marginRight: '8px' }}>Q{qi + 1}</span>
              {q.text}
            </div>
            {isOpen(q) && (
              <>
                <div style={{ fontSize: '0.75rem', color: 'var(--ink-muted)', marginBottom: '6px' }}>Written answer · {q.points} points · marked by the company</div>
                <textarea value={texts[qi] || ''} rows={7} maxLength={6000} placeholder="Type your answer here…"
                  onChange={(e) => setTexts((prev) => { const n = [...prev]; n[qi] = e.target.value; return n })} style={{ width: '100%' }} />
              </>
            )}
            {!isOpen(q) && <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
              {q.options.map((opt, oi) => {
                const selected = answers[qi] === oi
                return (
                  <button key={oi} type="button" onClick={() => setAnswers((prev) => { const n = [...prev]; n[qi] = oi; return n })}
                    style={{ textAlign: 'left', padding: '10px 14px', borderRadius: 'var(--radius-sm)', border: `2px solid ${selected ? 'var(--primary)' : 'var(--border)'}`, background: selected ? 'var(--primary-soft)' : 'var(--bg)', color: selected ? 'var(--primary)' : 'var(--ink)', fontSize: '0.88rem', cursor: 'pointer', fontWeight: selected ? 600 : 400 }}>
                    <span style={{ fontFamily: 'var(--font-mono)', fontSize: '0.75rem', marginRight: '8px', color: selected ? 'var(--primary)' : 'var(--ink-muted)' }}>{String.fromCharCode(65 + oi)}.</span>
                    {opt}
                  </button>
                )
              })}
            </div>}
          </div>
        ))}

        {error && <p className="error-msg" style={{ marginTop: '12px' }}>{error}</p>}

        <div style={{ marginTop: '16px', display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
          <span style={{ fontSize: '0.85rem', color: 'var(--ink-muted)' }}>{answeredCount} / {exam?.questions.length} answered</span>
          <button className="btn btn--primary" onClick={handleSubmit} disabled={submitting || answeredCount === 0}>
            {submitting ? 'Submitting…' : 'Submit Exam'}
          </button>
        </div>
      </div>
    </>
  )
}