const STATUS_STYLES = {
  SCHEDULED:  { color: 'var(--primary)',  bg: 'var(--primary-soft)', label: 'Scheduled' },
  COMPLETED:  { color: '#57655F',         bg: 'var(--surface)',      label: 'Completed' },
  CANCELLED:  { color: 'var(--danger)',   bg: '#fdf0ef',             label: 'Cancelled' },
}

function formatDateTime(iso) {
  if (!iso) return '—'
  const d = new Date(iso)
  return d.toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' })
    + ' at '
    + d.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })
}

export default function InterviewCard({ interview, actions }) {
  const ss = STATUS_STYLES[interview.status] || STATUS_STYLES.SCHEDULED

  return (
    <div className="card" style={{ marginTop: '1rem' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.75rem' }}>
        <div>
          <div style={{ fontFamily: 'var(--font-display)', fontWeight: 600, fontSize: '1rem' }}>
            {interview.listingTitle}
          </div>
          <div style={{ fontSize: '0.82rem', color: 'var(--ink-muted)', marginTop: '0.15rem' }}>
            {interview.companyName}
            {interview.seekerName && ` · with ${interview.seekerName}`}
          </div>
        </div>
        <span style={{
          fontSize: '0.7rem', fontFamily: 'var(--font-mono)', fontWeight: 600,
          textTransform: 'uppercase', letterSpacing: '0.06em',
          color: ss.color, background: ss.bg,
          border: `1px solid ${ss.color}`,
          borderRadius: 'var(--radius-pill)', padding: '0.2rem 0.75rem', whiteSpace: 'nowrap',
        }}>
          {ss.label}
        </span>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '0.5rem 1.5rem', fontSize: '0.85rem', marginBottom: '0.75rem' }}>
        <div>
          <span style={{ fontWeight: 600, color: 'var(--ink)' }}>When </span>
          <span style={{ color: 'var(--ink-muted)' }}>{formatDateTime(interview.scheduledAt)}</span>
        </div>
        <div>
          <span style={{ fontWeight: 600, color: 'var(--ink)' }}>Duration </span>
          <span style={{ color: 'var(--ink-muted)' }}>{interview.durationMinutes} min</span>
        </div>
        {interview.meetingLink && (
          <div style={{ gridColumn: '1 / -1' }}>
            <span style={{ fontWeight: 600, color: 'var(--ink)' }}>Link </span>
            <a href={interview.meetingLink} target="_blank" rel="noreferrer" style={{ color: 'var(--primary)', wordBreak: 'break-all' }}>
              {interview.meetingLink}
            </a>
          </div>
        )}
      </div>

      {interview.notes && (
        <p style={{ fontSize: '0.82rem', color: 'var(--ink-muted)', borderLeft: '3px solid var(--border)', paddingLeft: '0.75rem', marginBottom: '0.75rem' }}>
          {interview.notes}
        </p>
      )}

      {actions && (
        <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
          {actions}
        </div>
      )}
    </div>
  )
}
