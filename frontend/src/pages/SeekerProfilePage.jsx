import { useState, useEffect } from 'react'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import TagInput from '../components/TagInput'
import ExperienceEditor from '../components/ExperienceEditor'
import ProjectEditor from '../components/ProjectEditor'
import { getMyProfile, updateSeekerProfile, uploadCv } from '../api/profileApi'
import { openCv } from '../api/cvApi'

const ALL_SECTORS = ['JOB', 'INTERNSHIP', 'FREELANCING']

export default function SeekerProfilePage() {
  const [form, setForm] = useState({ skills: [], yearsOfExperience: 0, experience: [], projects: [], githubLink: '', preferredSectors: [], country: '', city: '', coursework: [] })
  const [cvFile, setCvFile] = useState(null)
  const [cvUrl, setCvUrl] = useState('')
  const [saving, setSaving] = useState(false)
  const [uploading, setUploading] = useState(false)
  const [success, setSuccess] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    getMyProfile().then((res) => {
      const p = res.data
      setForm({ skills: p.skills || [], yearsOfExperience: p.yearsOfExperience || 0, experience: p.experience || [], projects: p.projects || [], githubLink: p.githubLink || '', preferredSectors: p.preferredSectors || [], country: p.country || '', city: p.city || '', coursework: p.coursework || [] })
      setCvUrl(p.cvUrl || '')
    }).catch(() => {})
  }, [])

  const toggleSector = (s) => setForm((f) => ({ ...f, preferredSectors: f.preferredSectors.includes(s) ? f.preferredSectors.filter((x) => x !== s) : [...f.preferredSectors, s] }))

  const handleSave = async () => {
    setSaving(true); setError(''); setSuccess('')
    try { await updateSeekerProfile(form); setSuccess('Profile saved.') }
    catch { setError('Failed to save.') }
    finally { setSaving(false) }
  }

  const handleCvUpload = async () => {
    if (!cvFile) return
    setUploading(true); setError('')
    try { const res = await uploadCv(cvFile); setCvUrl(res.data.cvUrl); setSuccess('CV uploaded.') }
    catch { setError('Failed to upload CV.') }
    finally { setUploading(false) }
  }

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '16px' }}>Edit Profile</h2>
          {success && <div className="success-banner">{success}</div>}
          {error && <p className="error-msg">{error}</p>}

          <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
            <div className="card__title">Skills</div>
            <TagInput value={form.skills} onChange={(v) => setForm((f) => ({ ...f, skills: v }))} placeholder="Add a skill and press Enter…" />
          </div>

          <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
            <div className="card__title">Years of Experience</div>
            <div className="field" style={{ marginBottom: 0 }}>
              <input type="number" min="0" max="50" value={form.yearsOfExperience}
                onChange={(e) => setForm((f) => ({ ...f, yearsOfExperience: Number(e.target.value) }))}
                style={{ maxWidth: '100px' }} />
              <span className="field-hint">Used by the auto-matching algorithm.</span>
            </div>
          </div>

          <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
            <div className="card__title">Preferred Tracks</div>
            <div className="sector-toggles">
              {ALL_SECTORS.map((s) => (
                <button key={s} type="button"
                  className={`sector-toggle${form.preferredSectors.includes(s) ? ' sector-toggle--active' : ''}`}
                  onClick={() => toggleSector(s)}>{s}</button>
              ))}
            </div>
          </div>

          <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
            <div className="card__title">Location &amp; coursework</div>
            <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
              <div className="field" style={{ flex: 1, minWidth: '160px' }}>
                <label>Country</label>
                <input value={form.country} onChange={(e) => setForm((f) => ({ ...f, country: e.target.value }))} placeholder="e.g. Sri Lanka" />
              </div>
              <div className="field" style={{ flex: 1, minWidth: '160px' }}>
                <label>City</label>
                <input value={form.city} onChange={(e) => setForm((f) => ({ ...f, city: e.target.value }))} placeholder="e.g. Colombo" />
              </div>
            </div>
            <div className="field" style={{ marginBottom: 0 }}>
              <label>Relevant coursework</label>
              <TagInput value={form.coursework} onChange={(v) => setForm((f) => ({ ...f, coursework: v }))} placeholder="e.g. Software Testing…" />
              <span className="field-hint">Counts as evidence for internships and entry-level roles.</span>
            </div>
          </div>

          <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
            <div className="card__title">GitHub</div>
            <div className="field" style={{ marginBottom: 0 }}>
              <input value={form.githubLink} onChange={(e) => setForm((f) => ({ ...f, githubLink: e.target.value }))} placeholder="https://github.com/yourname" />
            </div>
          </div>

          <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
            <div className="card__title">CV / Resume</div>
            {cvUrl && <p style={{ fontSize: '0.82rem', marginBottom: '10px', color: 'var(--ink-muted)' }}>Current: <a href="#" onClick={(e) => { e.preventDefault(); openCv(cvUrl).catch(() => setError('Could not open the CV.')) }}>View CV ↗</a></p>}
            <div style={{ display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' }}>
              <input type="file" accept=".pdf,.doc,.docx" onChange={(e) => setCvFile(e.target.files?.[0] ?? null)} style={{ fontSize: '0.85rem' }} />
              <button className="btn btn--outline btn--sm" onClick={handleCvUpload} disabled={!cvFile || uploading}>
                {uploading ? 'Uploading…' : 'Upload'}
              </button>
            </div>
          </div>

          <div className="card" style={{ padding: '20px', marginBottom: '8px' }}>
            <div className="card__title">Experience</div>
            <ExperienceEditor value={form.experience} onChange={(v) => setForm((f) => ({ ...f, experience: v }))} />
          </div>

          <div className="card" style={{ padding: '20px', marginBottom: '16px' }}>
            <div className="card__title">Projects</div>
            <ProjectEditor value={form.projects} onChange={(v) => setForm((f) => ({ ...f, projects: v }))} />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end' }}>
            <button className="btn btn--primary" onClick={handleSave} disabled={saving}>
              {saving ? 'Saving…' : 'Save Profile'}
            </button>
          </div>
        </div>
      </div>
    </>
  )
}