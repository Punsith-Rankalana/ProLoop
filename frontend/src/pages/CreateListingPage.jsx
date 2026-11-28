import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import TagInput from '../components/TagInput'
import { createListing } from '../api/listingApi'

const SECTORS = ['JOB', 'INTERNSHIP', 'FREELANCING']

export default function CreateListingPage() {
  const navigate = useNavigate()
  const [form, setForm] = useState({ title: '', description: '', sector: 'JOB', requiredSkills: [], requiredExperienceYears: 0, qualifications: '' })
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  const set = (field) => (e) => setForm((f) => ({ ...f, [field]: e.target.value }))

  const handleSubmit = async () => {
    if (!form.title) { setError('Title is required.'); return }
    setSaving(true); setError('')
    try {
      await createListing({ ...form, requiredExperienceYears: Number(form.requiredExperienceYears) })
      navigate('/listings/my')
    } catch (err) { setError(err.response?.data?.message || 'Failed to create listing.') }
    finally { setSaving(false) }
  }

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>Post a Listing</h2>
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '16px' }}>
            Define the role — the system will auto-match candidates for you.
          </p>

          {error && <p className="error-msg">{error}</p>}

          <div className="card" style={{ padding: '20px' }}>
            <div className="field">
              <label>Role Title</label>
              <input value={form.title} onChange={set('title')} placeholder="e.g. Frontend Developer Intern" autoFocus />
            </div>

            <div className="field">
              <label>Track</label>
              <div className="sector-toggles">
                {SECTORS.map((s) => (
                  <button key={s} type="button" className={`sector-toggle${form.sector === s ? ' sector-toggle--active' : ''}`} onClick={() => setForm((f) => ({ ...f, sector: s }))}>
                    {s}
                  </button>
                ))}
              </div>
            </div>

            <div className="field">
              <label>Description</label>
              <textarea value={form.description} onChange={set('description')} placeholder="What will the candidate be working on?" style={{ minHeight: '110px' }} />
            </div>

            <div className="field">
              <label>Required Skills</label>
              <TagInput value={form.requiredSkills} onChange={(v) => setForm((f) => ({ ...f, requiredSkills: v }))} placeholder="Add a skill and press Enter…" />
              <span className="field-hint">Candidates are ranked by how many of these they match.</span>
            </div>

            <div className="field">
              <label>Minimum Years of Experience</label>
              <input type="number" min="0" max="30" value={form.requiredExperienceYears} onChange={set('requiredExperienceYears')} style={{ maxWidth: '120px' }} />
            </div>

            <div className="field" style={{ marginBottom: 0 }}>
              <label>Qualifications (optional)</label>
              <textarea value={form.qualifications} onChange={set('qualifications')} placeholder="e.g. Must be enrolled in a CS programme" />
            </div>
          </div>

          <div style={{ marginTop: '16px', display: 'flex', gap: '10px', justifyContent: 'flex-end' }}>
            <button className="btn btn--ghost" onClick={() => navigate('/listings/my')}>Cancel</button>
            <button className="btn btn--primary" onClick={handleSubmit} disabled={saving}>
              {saving ? 'Posting…' : 'Post Listing'}
            </button>
          </div>
        </div>
      </div>
    </>
  )
}