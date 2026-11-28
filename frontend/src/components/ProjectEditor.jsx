export default function ProjectEditor({ value = [], onChange }) {
  const add = () => onChange([...value, { title: '', description: '', link: '' }])

  const update = (i, field, val) => {
    const updated = value.map((proj, idx) => (idx === i ? { ...proj, [field]: val } : proj))
    onChange(updated)
  }

  const remove = (i) => onChange(value.filter((_, idx) => idx !== i))

  return (
    <div className="repeating-section">
      {value.map((proj, i) => (
        <div key={i} className="repeating-item">
          <div className="repeating-item__header">
            <span className="repeating-item__title">Project {i + 1}</span>
            <button type="button" className="btn btn--danger btn--sm" onClick={() => remove(i)}>Remove</button>
          </div>
          <div className="field">
            <label>Title</label>
            <input value={proj.title} onChange={(e) => update(i, 'title', e.target.value)} placeholder="Project name" />
          </div>
          <div className="field">
            <label>Description</label>
            <textarea value={proj.description} onChange={(e) => update(i, 'description', e.target.value)} placeholder="What did you build and why?" />
          </div>
          <div className="field">
            <label>Link</label>
            <input value={proj.link} onChange={(e) => update(i, 'link', e.target.value)} placeholder="https://github.com/…" />
          </div>
        </div>
      ))}
      <button type="button" className="add-btn" onClick={add}>+ Add Project</button>
    </div>
  )
}
