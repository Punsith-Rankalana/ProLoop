import { useEffect, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import TagInput from '../components/TagInput'
import {
  approveExamDraft, generateExamDraft, getExamDraft, regenerateDraftQuestion, updateExamDraft,
} from '../api/examApi'

const blankMcq = () => ({ type: 'MULTIPLE_CHOICE', text: '', options: ['', ''], correctOptionIndex: 0, points: 1, rubric: [], answerKey: '' })
const blankOpen = () => ({ type: 'OPEN_ENDED', text: '', options: [], correctOptionIndex: 0, points: 2, rubric: [{ criterion: '', points: 2 }], answerKey: '' })

export default function ExamGeneratePage() {
  const { listingId } = useParams()
  const [params] = useSearchParams()
  const navigate = useNavigate()

  const [form, setForm] = useState({ jobCategory: '', skills: [], difficulty: 'MEDIUM', durationMinutes: 30, questionCount: 8, types: ['MULTIPLE_CHOICE', 'OPEN_ENDED'], instructions: '' })
  const [draft, setDraft] = useState(null)
  const [busy, setBusy] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const load = (d) => setDraft({ ...d, questions: d.questions.map((q) => ({ ...q, options: q.options || [], rubric: q.rubric || [] })) })

  useEffect(() => {
    const id = params.get('draft')
    if (id) {
      getExamDraft(id).then((r) => {
        // A copied draft belongs to its destination vacancy: make sure its own exam page is the one showing it.
        if (r.data.listingId !== listingId) { navigate(`/listings/${r.data.listingId}/exam/generate?draft=${id}`, { replace: true }); return }
        load(r.data)
      }).catch(() => setError('Could not open that draft.'))
    }
  }, [params])

  const run = async (name, fn, okMessage) => {
    setBusy(name); setError(''); setNotice('')
    try { const r = await fn(); load(r.data); if (okMessage) setNotice(okMessage(r.data)) }
    catch (e) { setError(e.response?.data?.message || 'That did not work. Please try again.') }
    finally { setBusy('') }
  }

  const toggleType = (t) => setForm((f) => ({ ...f, types: f.types.includes(t) ? f.types.filter((x) => x !== t) : [...f.types, t] }))

  const generate = () => run('generate', () => generateExamDraft({
    listingId, jobCategory: form.jobCategory || null, skills: form.skills, difficulty: form.difficulty,
    durationMinutes: Number(form.durationMinutes) || 0, questionCount: Number(form.questionCount) || 8,
    questionTypes: form.types.length ? form.types : ['MULTIPLE_CHOICE'], instructions: form.instructions || null,
  }), (d) => (d.reused ? 'You already generated this exact request, so the same draft is shown. No new AI call was made.' : 'Draft ready. Check every question, then approve.'))

  const toRequest = () => ({
    title: draft.title, timeLimitMinutes: Number(draft.timeLimitMinutes) || 0,
    questions: draft.questions.map((q) => ({
      type: q.type, text: q.text, options: q.type === 'MULTIPLE_CHOICE' ? q.options : [], correctOptionIndex: q.correctOptionIndex,
      points: Number(q.points) || 1, rubric: q.type === 'OPEN_ENDED' ? q.rubric.map((r) => ({ criterion: r.criterion, points: Number(r.points) || 0 })) : [],
      answerKey: q.answerKey || null, skill: q.skill || null,
    })),
  })

  const save = () => run('save', () => updateExamDraft(draft.id, toRequest()), () => 'Saved.')
  const approve = async () => {
    setBusy('approve'); setError(''); setNotice('')
    try {
      await updateExamDraft(draft.id, toRequest())            // approve exactly what is on screen
      const r = await approveExamDraft(draft.id); load(r.data)
      setNotice(`Approved as exam version ${r.data.approvedExamVersion}. It can now be assigned to shortlisted applicants.`)
    } catch (e) { setError(e.response?.data?.message || 'Could not approve.') }
    finally { setBusy('') }
  }
  const regenerate = (i) => run(`regen${i}`, async () => {
    await updateExamDraft(draft.id, toRequest())            // keep the edits made so far
    return regenerateDraftQuestion(draft.id, i, null)
  }, () => `Question ${i + 1} was replaced. The others were not changed.`)

  const setQ = (i, patch) => setDraft((d) => ({ ...d, questions: d.questions.map((q, k) => (k === i ? { ...q, ...patch } : q)) }))
  const addQ = (q) => setDraft((d) => ({ ...d, questions: [...d.questions, q] }))
  const delQ = (i) => setDraft((d) => ({ ...d, questions: d.questions.filter((_, k) => k !== i) }))
  const approved = !!draft?.approvedExamId

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <button className="btn btn--ghost btn--sm" style={{ marginBottom: '12px' }} onClick={() => navigate(`/listings/${listingId}/exam/preview`)}>← Back to exam</button>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>Assessment draft</h2>
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '12px' }}>
            The AI only writes a draft. You edit it and approve it. Candidates only ever see an approved version, and an approved version never changes.
          </p>
          {error && <p className="error-msg">{error}</p>}
          {notice && <div className="success-banner">{notice}</div>}

          {!draft && (
            <div className="card" style={{ padding: '18px' }}>
              <div className="field"><label>Job category (optional)</label>
                <input value={form.jobCategory} onChange={(e) => setForm({ ...form, jobCategory: e.target.value })} placeholder="e.g. QA & testing" /></div>
              <div className="field"><label>Skills to test</label>
                <TagInput value={form.skills} onChange={(v) => setForm({ ...form, skills: v })} placeholder="e.g. Postman, test cases…" /></div>
              <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
                <div className="field"><label>Difficulty</label>
                  <select value={form.difficulty} onChange={(e) => setForm({ ...form, difficulty: e.target.value })}>
                    <option value="EASY">Easy</option><option value="MEDIUM">Medium</option><option value="HARD">Hard</option></select></div>
                <div className="field"><label>Questions</label>
                  <input type="number" min="1" max="20" value={form.questionCount} onChange={(e) => setForm({ ...form, questionCount: e.target.value })} style={{ width: '90px' }} /></div>
                <div className="field"><label>Time limit (min, 0 = none)</label>
                  <input type="number" min="0" max="240" value={form.durationMinutes} onChange={(e) => setForm({ ...form, durationMinutes: e.target.value })} style={{ width: '110px' }} /></div>
              </div>
              <div className="field"><label>Question types</label>
                <label style={{ marginRight: '14px' }}><input type="checkbox" checked={form.types.includes('MULTIPLE_CHOICE')} onChange={() => toggleType('MULTIPLE_CHOICE')} /> Multiple choice</label>
                <label><input type="checkbox" checked={form.types.includes('OPEN_ENDED')} onChange={() => toggleType('OPEN_ENDED')} /> Written answers (you mark them)</label></div>
              <div className="field"><label>Your instructions (optional)</label>
                <textarea value={form.instructions} maxLength={1000} onChange={(e) => setForm({ ...form, instructions: e.target.value })} placeholder="e.g. Ask the candidate to write test cases and draft a bug report." /></div>
              <button className="btn btn--primary" disabled={busy === 'generate'} onClick={generate}>{busy === 'generate' ? 'Writing the draft…' : 'Generate draft'}</button>
              <span style={{ fontSize: '0.8rem', color: 'var(--ink-muted)', marginLeft: '10px' }}>One AI request. Without an AI key you can <a href={`/listings/${listingId}/exam/build`}>build the exam by hand</a>.</span>
            </div>
          )}

          {draft && (
            <>
              {draft.notes?.map((n) => <div key={n} className="success-banner" style={{ background: '#FEF3DC', color: '#7a5200' }}>{n}</div>)}
              {draft.problems?.length > 0 && !approved && (
                <div className="error-msg" style={{ marginBottom: '8px' }}>To fix before approving: {draft.problems.join(' ')}</div>
              )}
              <div className="card" style={{ padding: '14px', marginBottom: '10px', display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
                <div className="field" style={{ flex: 1, minWidth: '200px', marginBottom: 0 }}><label>Title</label>
                  <input disabled={approved} value={draft.title} onChange={(e) => setDraft({ ...draft, title: e.target.value })} /></div>
                <div className="field" style={{ marginBottom: 0 }}><label>Time limit (min)</label>
                  <input disabled={approved} type="number" min="0" value={draft.timeLimitMinutes} onChange={(e) => setDraft({ ...draft, timeLimitMinutes: e.target.value })} style={{ width: '100px' }} /></div>
              </div>

              {draft.questions.map((q, i) => (
                <div key={i} className="card" style={{ padding: '14px', marginBottom: '8px' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', gap: '8px', flexWrap: 'wrap' }}>
                    <b>Q{i + 1} · {q.type === 'OPEN_ENDED' ? 'Written answer' : 'Multiple choice'}{q.skill && ` · ${q.skill}`}</b>
                    {!approved && (
                      <span style={{ display: 'flex', gap: '6px' }}>
                        <button className="btn btn--ghost btn--sm" disabled={!!busy} onClick={() => regenerate(i)}>{busy === `regen${i}` ? 'Replacing…' : 'Regenerate this question'}</button>
                        <button className="btn btn--ghost btn--sm" disabled={!!busy} onClick={() => delQ(i)}>Remove</button>
                      </span>
                    )}
                  </div>
                  <textarea disabled={approved} value={q.text} rows={2} onChange={(e) => setQ(i, { text: e.target.value })} style={{ width: '100%', margin: '6px 0' }} />

                  {q.type === 'MULTIPLE_CHOICE' && q.options.map((o, oi) => (
                    <div key={oi} style={{ display: 'flex', gap: '6px', alignItems: 'center', marginBottom: '4px' }}>
                      <input type="radio" disabled={approved} checked={q.correctOptionIndex === oi} onChange={() => setQ(i, { correctOptionIndex: oi })} title="Correct answer" />
                      <input disabled={approved} value={o} style={{ flex: 1 }} onChange={(e) => setQ(i, { options: q.options.map((x, k) => (k === oi ? e.target.value : x)) })} />
                      {!approved && q.options.length > 2 && <button className="btn btn--ghost btn--sm" onClick={() => setQ(i, { options: q.options.filter((_, k) => k !== oi), correctOptionIndex: 0 })}>✕</button>}
                    </div>
                  ))}
                  {q.type === 'MULTIPLE_CHOICE' && !approved && q.options.length < 6 && (
                    <button className="btn btn--ghost btn--sm" onClick={() => setQ(i, { options: [...q.options, ''] })}>+ option</button>
                  )}

                  {q.type === 'OPEN_ENDED' && (
                    <>
                      <div style={{ fontSize: '0.8rem', fontWeight: 700, marginTop: '4px' }}>Marking rubric (points must add up to {q.rubric.reduce((s, r) => s + (Number(r.points) || 0), 0)})</div>
                      {q.rubric.map((r, ri) => (
                        <div key={ri} style={{ display: 'flex', gap: '6px', marginBottom: '4px' }}>
                          <input disabled={approved} value={r.criterion} placeholder="What to look for" style={{ flex: 1 }}
                            onChange={(e) => setQ(i, { rubric: q.rubric.map((x, k) => (k === ri ? { ...x, criterion: e.target.value } : x)) })} />
                          <input disabled={approved} type="number" min="1" value={r.points} style={{ width: '70px' }}
                            onChange={(e) => { const rubric = q.rubric.map((x, k) => (k === ri ? { ...x, points: e.target.value } : x)); setQ(i, { rubric, points: rubric.reduce((s, y) => s + (Number(y.points) || 0), 0) }) }} />
                          {!approved && q.rubric.length > 1 && <button className="btn btn--ghost btn--sm" onClick={() => { const rubric = q.rubric.filter((_, k) => k !== ri); setQ(i, { rubric, points: rubric.reduce((s, y) => s + (Number(y.points) || 0), 0) }) }}>✕</button>}
                        </div>
                      ))}
                      {!approved && q.rubric.length < 6 && <button className="btn btn--ghost btn--sm" onClick={() => setQ(i, { rubric: [...q.rubric, { criterion: '', points: 1 }], points: q.rubric.reduce((s, y) => s + (Number(y.points) || 0), 0) + 1 })}>+ criterion</button>}
                      <textarea disabled={approved} value={q.answerKey || ''} rows={2} placeholder="Answer key: what a strong answer contains" style={{ width: '100%', marginTop: '6px' }} onChange={(e) => setQ(i, { answerKey: e.target.value })} />
                    </>
                  )}
                  {q.type === 'MULTIPLE_CHOICE' && (
                    <div style={{ fontSize: '0.8rem', marginTop: '4px' }}>Points: <input disabled={approved} type="number" min="1" max="20" value={q.points} style={{ width: '70px' }} onChange={(e) => setQ(i, { points: e.target.value })} /></div>
                  )}
                </div>
              ))}

              {!approved && (
                <div style={{ display: 'flex', gap: '8px', margin: '8px 0', flexWrap: 'wrap' }}>
                  <button className="btn btn--outline btn--sm" onClick={() => addQ(blankMcq())}>+ Multiple choice</button>
                  <button className="btn btn--outline btn--sm" onClick={() => addQ(blankOpen())}>+ Written answer</button>
                </div>
              )}

              <div style={{ display: 'flex', gap: '10px', justifyContent: 'flex-end', marginTop: '12px', flexWrap: 'wrap' }}>
                {approved ? (
                  <>
                    <button className="btn btn--ghost" onClick={() => navigate(`/listings/${listingId}/exam/preview`)}>View the exam</button>
                    <button className="btn btn--primary" onClick={() => navigate(`/listings/${listingId}/applications`)}>Assign to shortlisted applicants</button>
                  </>
                ) : (
                  <>
                    <button className="btn btn--ghost" disabled={!!busy} onClick={save}>{busy === 'save' ? 'Saving…' : 'Save draft'}</button>
                    <button className="btn btn--primary" disabled={!!busy} onClick={approve}>{busy === 'approve' ? 'Approving…' : 'Approve and publish'}</button>
                  </>
                )}
              </div>
            </>
          )}
        </div>
      </div>
    </>
  )
}
