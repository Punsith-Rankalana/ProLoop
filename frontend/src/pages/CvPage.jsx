import { useEffect, useState } from 'react'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { createBuilderCv, getCvVersion, listCvVersions, openCv, uploadCvVersion } from '../api/cvApi'

const STATUS = {
  READY: ['Read', '#1a7f4b'], PENDING: ['Waiting to be read', '#7a5200'], RUNNING: ['Being read…', '#7a5200'],
  UNREADABLE: ['Could not be read', '#b3261e'], FAILED: ['Could not be read', '#b3261e'],
}

function Preview({ c }) {
  const list = (title, items) => items?.length > 0 && (
    <div style={{ marginTop: '8px' }}>
      <div style={{ fontWeight: 700, fontSize: '0.8rem' }}>{title}</div>
      <ul style={{ margin: '2px 0 0 18px', padding: 0, fontSize: '0.85rem' }}>{items.map((x, i) => <li key={i}>{x}</li>)}</ul>
    </div>
  )
  return (
    <div style={{ marginTop: '10px', padding: '10px', background: 'var(--surface-2, #f7f7f8)', borderRadius: '8px' }}>
      {c.summary && <p style={{ fontSize: '0.85rem' }}>{c.summary}</p>}
      {list('Skills', c.skills)}
      {list('Work history', c.experience?.map((e) => `${e.role}${e.organization ? ` at ${e.organization}` : ''}${e.duration ? ` (${e.duration})` : ' (no dates)'}${e.description ? ` – ${e.description}` : ''}`))}
      {list('Projects', c.projects?.map((p) => `${p.title}${p.description ? ` – ${p.description}` : ''}`))}
      {list('Coursework', c.coursework)}
    </div>
  )
}

export default function CvPage() {
  const [versions, setVersions] = useState([])
  const [open, setOpen] = useState({})    // id -> detail
  const [label, setLabel] = useState('')
  const [file, setFile] = useState(null)
  const [busy, setBusy] = useState(false)
  const [msg, setMsg] = useState('')
  const [error, setError] = useState('')

  const load = () => listCvVersions().then((r) => setVersions(r.data)).catch(() => setError('Could not load your CVs.'))
  useEffect(() => { load() }, [])
  // While a file is still being read, check again every few seconds.
  useEffect(() => {
    if (!versions.some((v) => v.extractionStatus === 'PENDING' || v.extractionStatus === 'RUNNING')) return undefined
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [versions])

  const run = async (fn, done) => {
    setBusy(true); setError(''); setMsg('')
    try { await fn(); setMsg(done); await load() }
    catch (e) { setError(e.response?.data?.message || 'That did not work. Please try again.') }
    finally { setBusy(false) }
  }

  const toggle = async (id) => {
    if (open[id]) { setOpen((o) => { const n = { ...o }; delete n[id]; return n }); return }
    const r = await getCvVersion(id)
    setOpen((o) => ({ ...o, [id]: r.data }))
  }

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>My CVs</h2>
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '12px' }}>
            A saved CV never changes. When you apply you choose one, and the company sees exactly that version. To change something, save a new version.
          </p>

          {error && <p className="error-msg">{error}</p>}
          {msg && <div className="success-banner">{msg}</div>}

          <div className="card" style={{ padding: '16px', marginBottom: '12px' }}>
            <div className="card__title">Create from your profile</div>
            <p style={{ fontSize: '0.82rem', color: 'var(--ink-muted)' }}>Saves a snapshot of your skills, work history, projects and coursework as they are right now.</p>
            <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', marginTop: '6px' }}>
              <input value={label} onChange={(e) => setLabel(e.target.value)} placeholder="Name, e.g. QA internship CV (optional)" style={{ flex: 1, minWidth: '200px' }} />
              <button className="btn btn--primary btn--sm" disabled={busy} onClick={() => run(() => createBuilderCv({ label }).then(() => setLabel('')), 'Saved a new CV version.')}>Save from profile</button>
            </div>
          </div>

          <div className="card" style={{ padding: '16px', marginBottom: '12px' }}>
            <div className="card__title">Upload a file</div>
            <p style={{ fontSize: '0.82rem', color: 'var(--ink-muted)' }}>PDF or Word (.docx). We read it in the background; you can apply before that finishes.</p>
            <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', marginTop: '6px' }}>
              <input type="file" accept=".pdf,.docx,.doc" onChange={(e) => setFile(e.target.files?.[0] || null)} />
              <button className="btn btn--outline btn--sm" disabled={busy || !file} onClick={() => run(() => uploadCvVersion(file).then(() => setFile(null)), 'Uploaded. We are reading it now.')}>Upload</button>
            </div>
          </div>

          {versions.length === 0 && <p style={{ color: 'var(--ink-muted)' }}>You have no saved CVs yet.</p>}
          {versions.map((v) => {
            const [text, color] = STATUS[v.extractionStatus] || ['', 'inherit']
            return (
              <div key={v.id} className="feed-card">
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: '12px', flexWrap: 'wrap' }}>
                  <div>
                    <div style={{ fontWeight: 700 }}>Version {v.version} · {v.label}</div>
                    <div style={{ fontSize: '0.8rem', color: 'var(--ink-muted)' }}>
                      {v.source === 'UPLOAD' ? 'Uploaded file' : 'From your profile'}{v.createdAt && ` · ${new Date(v.createdAt).toLocaleDateString()}`}
                      {' · '}<span style={{ color }}>{text}</span>
                    </div>
                    {v.extractionStatus === 'READY' && !v.enriched && v.source === 'UPLOAD' && (
                      <div style={{ fontSize: '0.78rem', color: '#7a5200' }}>Only skills were read from this file. Add work history to your profile and save a new version for a fuller match.</div>
                    )}
                  </div>
                  <div style={{ display: 'flex', gap: '6px' }}>
                    <button className="btn btn--ghost btn--sm" onClick={() => toggle(v.id)}>{open[v.id] ? 'Hide' : 'Preview'}</button>
                    {v.source === 'UPLOAD' && <button className="btn btn--ghost btn--sm" onClick={() => openCv(`/cv/versions/${v.id}/download`).catch(() => setError('Could not open the file.'))}>Open file</button>}
                  </div>
                </div>
                {open[v.id]?.content && <Preview c={open[v.id].content} />}
              </div>
            )
          })}
        </div>
      </div>
    </>
  )
}
