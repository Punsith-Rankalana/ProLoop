import { useState } from 'react'

/**
 * StarRating
 *   value     — current score (1-5)
 *   onChange  — if provided, renders interactive stars; omit for display-only
 *   size      — 'sm' | 'md' (default 'md')
 */
export default function StarRating({ value = 0, onChange, size = 'md' }) {
  const [hovered, setHovered] = useState(0)
  const interactive = !!onChange
  const fontSize = size === 'sm' ? '1rem' : '1.5rem'
  const active = hovered || value

  return (
    <div
      style={{ display: 'inline-flex', gap: '0.15rem', cursor: interactive ? 'pointer' : 'default' }}
      onMouseLeave={() => interactive && setHovered(0)}
    >
      {[1, 2, 3, 4, 5].map((star) => (
        <span
          key={star}
          style={{
            fontSize,
            color: star <= active ? '#E8A33D' : 'var(--border)',
            transition: 'color 0.1s',
            userSelect: 'none',
          }}
          onMouseEnter={() => interactive && setHovered(star)}
          onClick={() => interactive && onChange(star)}
        >
          ★
        </span>
      ))}
    </div>
  )
}
