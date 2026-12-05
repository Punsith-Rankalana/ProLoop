/** One matched vacancy: score, why, and what is missing. Used by the matches page and the assistant. */
export default function VacancyCard({ c, onOpen, onCheckFit }) {
  const where = c.workMode === 'REMOTE' ? 'Remote'
    : [c.officeCity, c.officeCountry].filter(Boolean).join(', ') + (c.workMode === 'HYBRID' ? ' · Hybrid' : c.workMode === 'ON_SITE' ? ' · On-site' : '')
  return (
    <div className="feed-card" style={{ ...(c.topMatch ? { borderColor: 'var(--primary)', borderWidth: '2px' } : {}) }}>
      {c.topMatch && <div style={{ fontSize: '0.72rem', fontWeight: 700, color: 'var(--primary)', marginBottom: '4px' }}>★ TOP MATCH</div>}
      <div style={{ display: 'flex', justifyContent: 'space-between', gap: '12px' }}>
        <div onClick={() => onOpen?.(c.id)} style={{ cursor: onOpen ? 'pointer' : 'default' }}>
          <div style={{ fontWeight: 700 }}>{c.title}</div>
          <div style={{ fontSize: '0.82rem', color: 'var(--ink-muted)' }}>
            {c.companyName} · {c.sector}{c.employmentType ? ` · ${c.employmentType === 'PART_TIME' ? 'Part-time' : 'Full-time'}` : ''}{where ? ` · ${where}` : ''}
          </div>
        </div>
        <div style={{ textAlign: 'right', whiteSpace: 'nowrap' }}>
          <div style={{ fontWeight: 700, fontSize: '1.1rem' }}>{c.score == null ? '—' : `${c.score}%`}</div>
          {c.needsReview && <div style={{ fontSize: '0.7rem', color: '#7a5200' }}>Needs review</div>}
        </div>
      </div>
      <ul style={{ margin: '8px 0 0 18px', padding: 0, fontSize: '0.82rem', color: 'var(--ink-muted)' }}>
        {c.explanation.map((line) => <li key={line}>{line}</li>)}
      </ul>
      {onCheckFit && (
        <div style={{ marginTop: '8px' }}>
          <button className="btn btn--outline btn--sm" onClick={() => onCheckFit(c.id)}>Check my fit</button>
        </div>
      )}
    </div>
  )
}