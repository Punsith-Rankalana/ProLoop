import { useState, useEffect } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { createExam, getExamForListing } from '../api/examApi'

const EMPTY_QUESTION = () => ({ text: '', options: ['', '', '', ''], correctOptionIndex: 0 })

export default function ExamBuilderPage() {
  const { listingId } = useParams()
  const navigate = useNavigate()

  const [title, setTitle] = useState('')
  const [timeLimitMinutes, setTimeLimitMinutes] = useState(0)
  const [questions, setQuestions] = useState([EMPTY_QUESTION()])
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [isEditing, setIsEditing] = useState(false)

  useEffect(() => {
    getExamForListing(listingId)
      .then((res) => {
        const exam = res.data
        if (!exam?.id) return
        setIsEditing(true)
        setTitle(exam.title || '')
        setTimeLimitMinutes(exam.timeLimitMinutes || 0)
        if (exam.questions?.length > 0) {
          setQuestions(exam.questions.map((q) => ({ text: q.text || '', options: q.options?.length >= 2 ? q.options : ['', ''], correctOptionIndex: 0 })))
        }
      })
      .catch(() => {})
  }, [listingId])

  const updateQuestion = (qi, field, value) => setQuestions((prev) => prev.map((q, i) => i === qi ? { ...q, [field]: value } : q))
  const updateOption = (qi, oi, value) => setQuestions((prev) => prev.map((q, i) => {
    if (i !== qi) return q
    const options = [...q.options]; options[oi] = value
    return { ...q, options }
  }))
  const addOption = (qi) => setQuestions((prev) => prev.map((q, i) => i === qi && q.options.length < 6 ? { ...q, options: [...q.options, ''] } : q))
  const removeOption = (qi, oi) => setQuestions((prev) => prev.map((q, i) => {
    if (i !== qi || q.options.length <= 2) return q
    const options = q.options.filter((_, idx) => idx !== oi)
    const correctOptionIndex = q.correctOptionIndex >= options.length ? options.length - 1 : q.correctOptionIndex
    return { ...q, options, correctOptionIndex }
  }))
  const addQuestion = () => setQuestions((prev) => [...prev, EMPTY_QUESTION()])
  const removeQuestion = (qi) => setQuestions((prev) => prev.length > 1 ? prev.filter((_, i) => i !== qi) : prev)

  const validate = () => {
    if (!title.trim()) return 'Please give the exam a title.'
    for (let i = 0; i < questions.length; i++) {
      const q = questions[i]
      if (!q.text.trim()) return `Question ${i + 1} needs text.`
      if (q.options.some((o) => !o.trim())) return `All options in question ${i + 1} must be filled in.`
    }
    return null
  }

  const handleSave = async () => {
    const err = validate()
    if (err) { setError(err); return }
    setSaving(true); setError('')
    try {
      await createExam(listingId, { title, timeLimitMinutes: Number(timeLimitMinutes), questions })
      navigate(`/listings/${listingId}/exam/attempts`)
    } catch (e) { setError(e.response?.data?.message || 'Failed to save exam.') }
    finally { setSaving(false) }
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
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>
            {isEditing ? 'View / Edit Exam' : 'Build Exam'}
          </h2>
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '16px' }}>
            {isEditing ? 'Update the questions below and re-mark correct answers before saving.' : 'Questions are multiple-choice.'}
          </p>

          {isEditing && <div className="info-banner" style={{ background: '#FEF3DC', color: '#7a5200', border: '1px solid #f0c97a' }}>⚠️ Correct answers aren't sent back from the server — please re-mark each correct option before saving.</div>}
          {error && <p className="error-msg">{error}</p>}

          <div className="card" style={{ padding: '20px', marginBottom: '12px' }}>
            <div className="field">
              <label>Exam Title</label>
              <input value={title} onChange={(e) => setTitle(e.target.value)} placeholder="e.g. React Fundamentals Assessment" autoFocus />
            </div>
            <div className="field" style={{ marginBottom: 0 }}>
              <label>Time Limit (minutes) — 0 = unlimited</label>
              <input type="number" min="0" max="180" value={timeLimitMinutes} onChange={(e) => setTimeLimitMinutes(e.target.value)} style={{ maxWidth: '120px' }} />
            </div>
          </div>

          {questions.map((q, qi) => (
            <div className="card" key={qi} style={{ padding: '16px', marginBottom: '8px' }}>
              <div className="repeating-item__header">
                <span className="repeating-item__title">Question {qi + 1}</span>
                <button type="button" className="btn btn--danger btn--sm" onClick={() => removeQuestion(qi)} disabled={questions.length === 1}>Remove</button>
              </div>
              <div className="field">
                <label>Question text</label>
                <textarea value={q.text} onChange={(e) => updateQuestion(qi, 'text', e.target.value)} placeholder="What does useEffect do in React?" style={{ minHeight: '70px' }} />
              </div>
              <label style={{ fontSize: '0.8rem', fontWeight: 600, display: 'block', marginBottom: '8px' }}>Options — click circle to mark correct</label>
              <div style={{ display: 'flex', flexDirection: 'column', gap: '6px', marginBottom: '8px' }}>
                {q.options.map((opt, oi) => (
                  <div key={oi} style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <button type="button" onClick={() => updateQuestion(qi, 'correctOptionIndex', oi)}
                      style={{ width: '20px', height: '20px', borderRadius: '50%', flexShrink: 0, border: `2px solid ${q.correctOptionIndex === oi ? 'var(--success)' : 'var(--border)'}`, background: q.correctOptionIndex === oi ? 'var(--success)' : 'transparent', cursor: 'pointer' }} />
                    <input value={opt} onChange={(e) => updateOption(qi, oi, e.target.value)} placeholder={`Option ${oi + 1}`}
                      style={{ flex: 1, background: 'var(--bg)', border: '1px solid var(--border)', borderRadius: 'var(--radius-sm)', padding: '8px 12px', fontSize: '0.88rem', outline: 'none', borderColor: q.correctOptionIndex === oi ? 'var(--success)' : undefined }} />
                    <button type="button" onClick={() => removeOption(qi, oi)} style={{ background: 'none', border: 'none', cursor: 'pointer', color: 'var(--ink-muted)', fontSize: '1.1rem' }} disabled={q.options.length <= 2}>×</button>
                  </div>
                ))}
              </div>
              {q.options.length < 6 && <button type="button" className="btn btn--ghost btn--sm" onClick={() => addOption(qi)}>+ Add option</button>}
            </div>
          ))}

          <button type="button" className="add-btn" onClick={addQuestion}>+ Add Question</button>

          <div style={{ marginTop: '16px', display: 'flex', gap: '10px', justifyContent: 'flex-end' }}>
            <button className="btn btn--ghost" onClick={() => navigate(`/listings/${listingId}/applications`)}>Cancel</button>
            <button className="btn btn--primary" onClick={handleSave} disabled={saving}>
              {saving ? 'Saving…' : isEditing ? `Update Exam (${questions.length})` : `Save Exam (${questions.length})`}
            </button>
          </div>
        </div>
      </div>
    </>
  )
}