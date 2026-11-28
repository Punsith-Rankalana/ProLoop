export default function ExperienceEditor({ value = [], onChange }) {
  const add = () =>
    onChange([...value, { role: '', organization: '', duration: '', description: '' }])

  const update = (i, field, val) => {
    const updated = value.map((exp, idx) => (idx === i ? { ...exp, [field]: val } : exp))
    onChange(updated)
  }

  const remove = (i) => onChange(value.filter((_, idx) => idx !== i))

  return (
    <div className="repeating-section">
      {value.map((exp, i) => (
        <div key={i} className="repeating-item">
          <div className="repeating-item__header">
            <span className="repeating-item__title">Experience {i + 1}</span>
            <button type="button" className="btn btn--danger btn--sm" onClick={() => remove(i)}>Remove</button>
          </div>
          <div className="field">
            <label>Role / Title</label>
            <input value={exp.role} onChange={(e) => update(i, 'role', e.target.value)} placeholder="e.g. Software Engineering Intern" />
          </div>
          <div className="field">
            <label>Organisation</label>
            <input value={exp.organization} onChange={(e) => update(i, 'organization', e.target.value)} placeholder="e.g. Acme Corp" />
          </div>
          <div className="field">
            <label>Duration</label>
            <input value={exp.duration} onChange={(e) => update(i, 'duration', e.target.value)} placeholder="e.g. Jun 2023 – Aug 2023" />
          </div>
          <div className="field">
            <label>Description</label>
            <textarea value={exp.description} onChange={(e) => update(i, 'description', e.target.value)} placeholder="What did you do?" />
          </div>
        </div>
      ))}
      <button type="button" className="add-btn" onClick={add}>+ Add Experience</button>
    </div>
  )
}
