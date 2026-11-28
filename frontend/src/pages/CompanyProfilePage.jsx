import { useState, useEffect } from 'react'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getMyProfile, updateCompanyProfile } from '../api/profileApi'

export default function CompanyProfilePage() {
  const [form, setForm] = useState({ companyName: '', description: '', website: '', location: '' })
  const [saving, setSaving] = useState(false)
  const [success, setSuccess] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    getMyProfile().then((res) => {
      const p = res.data
      setForm({ companyName: p.companyName || '', description: p.description || '', website: p.website || '', location: p.location || '' })
    }).catch(() => {})
  }, [])

  const set = (field) => (e) => setForm((f) => ({ ...f, [field]: e.target.value }))

  const handleSave = async () => {
    setSaving(true); setError(''); setSuccess('')
    try { await updateCompanyProfile(form); setSuccess('Company profile saved.') }
    catch { setError('Failed to save.') }
    finally { setSaving(false) }
  }

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '16px' }}>Company Profile</h2>
          {success && <div className="success-banner">{success}</div>}
          {error && <p className="error-msg">{error}</p>}

          <div className="card" style={{ padding: '20px' }}>
            <div className="field">
              <label>Company Name</label>
              <input value={form.companyName} onChange={set('companyName')} placeholder="Acme Corp" autoFocus />
            </div>
            <div className="field">
              <label>Description</label>
              <textarea value={form.description} onChange={set('description')} placeholder="What does your company do?" style={{ minHeight: '120px' }} />
            </div>
            <div className="field">
              <label>Website</label>
              <input value={form.website} onChange={set('website')} placeholder="https://acme.com" />
            </div>
            <div className="field" style={{ marginBottom: 0 }}>
              <label>Location</label>
              <input value={form.location} onChange={set('location')} placeholder="Colombo, Sri Lanka" />
            </div>
          </div>

          <div style={{ marginTop: '16px', display: 'flex', justifyContent: 'flex-end' }}>
            <button className="btn btn--primary" onClick={handleSave} disabled={saving}>
              {saving ? 'Saving…' : 'Save Profile'}
            </button>
          </div>
        </div>
      </div>
    </>
  )
}