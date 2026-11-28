import { useState } from 'react'

export default function TagInput({ value = [], onChange, placeholder = 'Add and press Enter…' }) {
  const [input, setInput] = useState('')

  const addTag = (raw) => {
    const tag = raw.trim()
    if (tag && !value.includes(tag)) {
      onChange([...value, tag])
    }
    setInput('')
  }

  const removeTag = (tag) => onChange(value.filter((t) => t !== tag))

  const onKeyDown = (e) => {
    if (e.key === 'Enter' || e.key === ',') {
      e.preventDefault()
      addTag(input)
    } else if (e.key === 'Backspace' && !input && value.length) {
      removeTag(value[value.length - 1])
    }
  }

  return (
    <div className="tag-input-wrap" onClick={() => document.getElementById('tag-field')?.focus()}>
      {value.map((tag) => (
        <span key={tag} className="tag-chip">
          {tag}
          <button type="button" className="tag-chip__remove" onClick={() => removeTag(tag)}>×</button>
        </span>
      ))}
      <input
        id="tag-field"
        className="tag-input-field"
        value={input}
        onChange={(e) => setInput(e.target.value)}
        onKeyDown={onKeyDown}
        onBlur={() => addTag(input)}
        placeholder={value.length === 0 ? placeholder : ''}
      />
    </div>
  )
}
