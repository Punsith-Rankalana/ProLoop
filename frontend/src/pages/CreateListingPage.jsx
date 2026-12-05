import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import TagInput from '../components/TagInput'
import { createListing, extractListingDraft } from '../api/listingApi'

const SECTORS = ['JOB', 'INTERNSHIP', 'FREELANCING']
const CATEGORIES = [
  ['SOFTWARE_ENGINEERING', 'Software engineering'], ['QA_TESTING', 'QA & testing'], ['DATA_AI', 'Data & AI'],
  ['DEVOPS_IT', 'DevOps & IT'], ['DESIGN', 'Design'], ['PRODUCT_PROJECT', 'Product & project'],
  ['CUSTOMER_SUPPORT', 'Customer support'], ['MARKETING_SALES', 'Marketing & sales'],
  ['FINANCE_HR_ADMIN', 'Finance, HR & admin'], ['OTHER', 'Other'],
]
const EMPTY = {
  title: '', description: '', sector: 'JOB', category: '', employmentType: '', workMode: '',
  officeCity: '', officeCountry: '', eligibleLocations: [], requiredSkills: [], preferredSkills: [],
  responsibilities: '', requiredExperienceYears: 0, experienceRole: '', experienceRequired: true,
  closesAt: '', qualifications: '',
}

const newDraftKey = () => (globalThis.crypto?.randomUUID?.() ?? `d${Date.now()}${Math.random().toString(36).slice(2)}`).slice(0, 60)
const isBlank = (v) => v === '' || v === null || v === undefined || (Array.isArray(v) && v.length === 0)

export default function CreateListingPage() {
  const navigate = useNavigate()
  const draftKey = useRef(newDraftKey())
  const [form, setForm] = useState(EMPTY)
  const [touched, setTouched] = useState(new Set())     // fields the recruiter set: AI never overwrites these
  const [suggested, setSuggested] = useState(new Set()) // fields filled by AI, still to be checked
  const [saving, setSaving] = useState(false)
  const [filling, setFilling] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const update = (field, value) => {
    setForm((f) => ({ ...f, [field]: value }))
    setTouched((t) => new Set(t).add(field))
    setSuggested((s) => { const n = new Set(s); n.delete(field); return n })
  }
  const set = (field) => (e) => update(field, e.target.value)
  const hint = (field) => suggested.has(field) && <span className="field-hint" style={{ color: 'var(--accent)' }}>Suggested from your description — please check.</span>

  const handleFill = async () => {
    if (!form.description.trim()) { setError('Paste a description first.'); return }
    setFilling(true); setError(''); setNotice('')
    const confirmed = {}
    touched.forEach((f) => {
      if (isBlank(form[f])) return
      if (f === 'responsibilities') confirmed.responsibilities = form.responsibilities.split('\n').map((x) => x.trim()).filter(Boolean)
      else if (f === 'closesAt' || f === 'qualifications' || f === 'title' || f === 'description') return
      else confirmed[f] = f === 'requiredExperienceYears' ? Number(form[f]) : form[f]
    })
    try {
      const { data } = await extractListingDraft({ draftKey: draftKey.current, title: form.title, description: form.description, confirmed })
      const d = data.draft
      const next = {}
      const fresh = new Set(suggested)
      const take = (field, value) => {
        if (touched.has(field) || isBlank(value)) return
        next[field] = value; fresh.add(field)
      }
      take('sector', d.sector); take('category', d.category); take('employmentType', d.employmentType); take('workMode', d.workMode)
      take('officeCity', d.officeCity); take('officeCountry', d.officeCountry)
      take('eligibleLocations', d.eligibleLocations); take('requiredSkills', d.requiredSkills); take('preferredSkills', d.preferredSkills)
      take('responsibilities', (d.responsibilities || []).join('\n'))
      take('requiredExperienceYears', d.requiredExperienceYears); take('experienceRole', d.experienceRole)
      if (typeof d.experienceRequired === 'boolean' && !touched.has('experienceRequired')) { next.experienceRequired = d.experienceRequired; fresh.add('experienceRequired') }
      setForm((f) => ({ ...f, ...next }))
      setSuggested(fresh)
      setNotice(`${data.fromCache ? 'Reused the earlier result for this description. ' : ''}Fields the description did not state clearly were left blank. Review everything before posting.`)
    } catch (err) {
      setError(err.response?.data?.message || 'Could not fill from the description. You can fill in the form by hand.')
    } finally { setFilling(false) }
  }

  const handleSubmit = async () => {
    if (!form.title) { setError('Title is required.'); return }
    if ((form.workMode === 'ON_SITE' || form.workMode === 'HYBRID') && (!form.officeCity || !form.officeCountry)) {
      setError('Office city and country are required for on-site and hybrid roles.'); return
    }
    setSaving(true); setError('')
    try {
      await createListing({
        title: form.title, description: form.description, sector: form.sector,
        category: form.category || null, employmentType: form.employmentType || null, workMode: form.workMode || null,
        officeCity: form.officeCity || null, officeCountry: form.officeCountry || null,
        eligibleLocations: form.workMode === 'REMOTE' ? form.eligibleLocations : [],
        requiredSkills: form.requiredSkills, preferredSkills: form.preferredSkills,
        responsibilities: form.responsibilities.split('\n').map((x) => x.trim()).filter(Boolean),
        requiredExperienceYears: Number(form.requiredExperienceYears) || 0,
        experienceRole: form.experienceRole || null, experienceRequired: form.experienceRequired,
        closesAt: form.closesAt ? `${form.closesAt}T23:59:59Z` : null,
        qualifications: form.qualifications,
        structureSource: suggested.size > 0 || notice ? 'AI_ASSISTED' : 'MANUAL',
      })
      navigate('/listings/my')
    } catch (err) { setError(err.response?.data?.message || 'Failed to create listing.') }
    finally { setSaving(false) }
  }

  const needsOffice = form.workMode === 'ON_SITE' || form.workMode === 'HYBRID'

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700, marginBottom: '4px' }}>Post a Listing</h2>
          <p style={{ fontSize: '0.85rem', color: 'var(--ink-muted)', marginBottom: '16px' }}>
            Define the role. The more precisely you describe it, the better candidates are matched.
          </p>

          {error && <p className="error-msg">{error}</p>}
          {notice && <div className="success-banner">{notice}</div>}

          <div className="card" style={{ padding: '20px' }}>
            <div className="field">
              <label>Role Title</label>
              <input value={form.title} onChange={set('title')} placeholder="e.g. QA Intern" autoFocus />
            </div>

            <div className="field">
              <label>Type</label>
              <div className="sector-toggles">
                {SECTORS.map((s) => (
                  <button key={s} type="button" className={`sector-toggle${form.sector === s ? ' sector-toggle--active' : ''}`} onClick={() => update('sector', s)}>{s}</button>
                ))}
              </div>
              {hint('sector')}
            </div>

            <div className="field">
              <label>Description</label>
              <textarea value={form.description} onChange={set('description')} placeholder="What will the candidate be working on?" style={{ minHeight: '110px' }} />
              <div style={{ display: 'flex', gap: '10px', alignItems: 'center', marginTop: '6px', flexWrap: 'wrap' }}>
                <button type="button" className="btn btn--outline btn--sm" onClick={handleFill} disabled={filling || !form.description.trim()}>
                  {filling ? 'Reading…' : 'Fill from description'}
                </button>
                <span className="field-hint">Optional. Sends this text to AI once, and only when you click. You can edit everything afterwards.</span>
              </div>
            </div>

            <div className="field">
              <label>Category</label>
              <select value={form.category} onChange={set('category')}>
                <option value="">Not specified</option>
                {CATEGORIES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
              </select>
              {hint('category')}
            </div>

            <div style={{ display: 'flex', gap: '16px', flexWrap: 'wrap' }}>
              <div className="field" style={{ flex: 1, minWidth: '160px' }}>
                <label>Hours</label>
                <select value={form.employmentType} onChange={set('employmentType')}>
                  <option value="">Not specified</option>
                  <option value="FULL_TIME">Full-time</option>
                  <option value="PART_TIME">Part-time</option>
                </select>
                {hint('employmentType')}
              </div>
              <div className="field" style={{ flex: 1, minWidth: '160px' }}>
                <label>Work mode</label>
                <select value={form.workMode} onChange={set('workMode')}>
                  <option value="">Not specified</option>
                  <option value="REMOTE">Remote</option>
                  <option value="HYBRID">Hybrid</option>
                  <option value="ON_SITE">On-site</option>
                </select>
                {hint('workMode')}
              </div>
            </div>

            {needsOffice && (
              <div style={{ display: 'flex', gap: '16px', flexWrap: 'wrap' }}>
                <div className="field" style={{ flex: 1, minWidth: '160px' }}>
                  <label>Office city</label>
                  <input value={form.officeCity} onChange={set('officeCity')} />
                  {hint('officeCity')}
                </div>
                <div className="field" style={{ flex: 1, minWidth: '160px' }}>
                  <label>Office country</label>
                  <input value={form.officeCountry} onChange={set('officeCountry')} />
                  {hint('officeCountry')}
                </div>
              </div>
            )}

            {form.workMode === 'REMOTE' && (
              <div className="field">
                <label>Eligible locations (remote)</label>
                <TagInput value={form.eligibleLocations} onChange={(v) => update('eligibleLocations', v)} placeholder="e.g. Sri Lanka, India…" />
                <span className="field-hint">Leave empty if candidates can live anywhere.</span>
                {hint('eligibleLocations')}
              </div>
            )}

            <div className="field">
              <label>Required Skills</label>
              <TagInput value={form.requiredSkills} onChange={(v) => update('requiredSkills', v)} placeholder="Add a skill and press Enter…" />
              <span className="field-hint">Leave empty if the role has no must-have skills.</span>
              {hint('requiredSkills')}
            </div>

            <div className="field">
              <label>Preferred Skills</label>
              <TagInput value={form.preferredSkills} onChange={(v) => update('preferredSkills', v)} placeholder="Nice to have…" />
              {hint('preferredSkills')}
            </div>

            <div className="field">
              <label>Responsibilities (one per line)</label>
              <textarea value={form.responsibilities} onChange={set('responsibilities')} placeholder={'Write test cases for new features\nReport bugs'} />
              {hint('responsibilities')}
            </div>

            <div style={{ display: 'flex', gap: '16px', flexWrap: 'wrap' }}>
              <div className="field" style={{ minWidth: '140px' }}>
                <label>Minimum years of relevant experience</label>
                <input type="number" min="0" max="30" value={form.requiredExperienceYears} onChange={set('requiredExperienceYears')} style={{ maxWidth: '120px' }} />
                {hint('requiredExperienceYears')}
              </div>
              <div className="field" style={{ flex: 1, minWidth: '200px' }}>
                <label>Experience must be in</label>
                <input value={form.experienceRole} onChange={set('experienceRole')} placeholder="e.g. QA or API testing" />
                {hint('experienceRole')}
              </div>
              <div className="field" style={{ minWidth: '160px' }}>
                <label>Experience is</label>
                <select value={form.experienceRequired ? 'required' : 'preferred'} onChange={(e) => update('experienceRequired', e.target.value === 'required')}>
                  <option value="required">Required</option>
                  <option value="preferred">Preferred</option>
                </select>
              </div>
            </div>

            <div className="field">
              <label>Application deadline (optional)</label>
              <input type="date" value={form.closesAt} onChange={set('closesAt')} style={{ maxWidth: '200px' }} />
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
