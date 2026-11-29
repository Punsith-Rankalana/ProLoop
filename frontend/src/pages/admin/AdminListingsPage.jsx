import { useEffect, useState } from 'react'
import AdminLayout from '../../components/AdminLayout'
import { getAdminListings, deleteListing } from '../../api/adminApi'

const SECTOR_COLORS = {
  JOB:         { color: '#38bdf8', bg: 'rgba(56,189,248,0.12)'  },
  INTERNSHIP:  { color: '#fbbf24', bg: 'rgba(251,191,36,0.12)'  },
  FREELANCING: { color: '#c084fc', bg: 'rgba(192,132,252,0.12)' },
}

const STATUS_COLORS = {
  OPEN:   { color: '#34d399', bg: 'rgba(52,211,153,0.12)'  },
  CLOSED: { color: '#64748b', bg: 'rgba(100,116,139,0.12)' },
}

export default function AdminListingsPage() {
  const [listings, setListings] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [sectorFilter, setSectorFilter] = useState('ALL')
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [confirmDelete, setConfirmDelete] = useState(null)
  const [deleting, setDeleting] = useState(null)

  useEffect(() => {
    getAdminListings().then((r) => setListings(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  const handleDelete = async (id) => {
    setDeleting(id)
    try {
      await deleteListing(id)
      setListings((prev) => prev.filter((l) => l.id !== id))
    } catch {} finally { setDeleting(null); setConfirmDelete(null) }
  }

  const q = search.trim().toLowerCase()
  const filtered = listings.filter((l) => {
    const matchSearch = !q || l.title?.toLowerCase().includes(q) || l.companyName?.toLowerCase().includes(q)
    const matchSector = sectorFilter === 'ALL' || l.sector === sectorFilter
    const matchStatus = statusFilter === 'ALL' || l.status === statusFilter
    return matchSearch && matchSector && matchStatus
  })

  return (
    <AdminLayout title="Listings">
      {confirmDelete && (
        <div style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.6)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 200 }}>
          <div style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '12px', padding: '24px', maxWidth: '380px', width: '100%' }}>
            <h3 style={{ color: '#f1f5f9', fontFamily: 'var(--font-display)', marginBottom: '8px' }}>Delete listing?</h3>
            <p style={{ color: '#94a3b8', fontSize: '0.875rem', marginBottom: '20px' }}>
              Remove <strong style={{ color: '#f1f5f9' }}>{confirmDelete.title}</strong>? This cannot be undone.
            </p>
            <div style={{ display: 'flex', gap: '10px', justifyContent: 'flex-end' }}>
              <button onClick={() => setConfirmDelete(null)} style={{ background: 'none', border: '1px solid #334155', borderRadius: '6px', color: '#94a3b8', cursor: 'pointer', padding: '6px 16px', fontSize: '0.85rem', fontFamily: 'var(--font-body)' }}>Cancel</button>
              <button onClick={() => handleDelete(confirmDelete.id)} disabled={deleting === confirmDelete.id}
                style={{ background: '#ef4444', border: 'none', borderRadius: '6px', color: '#fff', cursor: 'pointer', padding: '6px 16px', fontSize: '0.85rem', fontWeight: 600, fontFamily: 'var(--font-body)' }}>
                {deleting === confirmDelete.id ? 'Deleting…' : 'Delete'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Filters */}
      <div style={{ display: 'flex', gap: '12px', marginBottom: '20px', flexWrap: 'wrap' }}>
        <input
          placeholder="Search title or company…"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '8px', color: '#f1f5f9', padding: '8px 14px', fontSize: '0.875rem', outline: 'none', minWidth: '240px' }}
        />
        <select value={sectorFilter} onChange={(e) => setSectorFilter(e.target.value)}
          style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '8px', color: '#f1f5f9', padding: '8px 14px', fontSize: '0.875rem', outline: 'none', cursor: 'pointer' }}>
          <option value="ALL">All Sectors</option>
          <option value="JOB">Job</option>
          <option value="INTERNSHIP">Internship</option>
          <option value="FREELANCING">Freelancing</option>
        </select>
        <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}
          style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '8px', color: '#f1f5f9', padding: '8px 14px', fontSize: '0.875rem', outline: 'none', cursor: 'pointer' }}>
          <option value="ALL">All Status</option>
          <option value="OPEN">Open</option>
          <option value="CLOSED">Closed</option>
        </select>
        <span style={{ color: '#64748b', fontSize: '0.82rem', alignSelf: 'center' }}>{filtered.length} listing{filtered.length !== 1 ? 's' : ''}</span>
      </div>

      {loading && <p style={{ color: '#64748b' }}>Loading…</p>}

      {!loading && (
        <div style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '12px', overflow: 'hidden' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid #334155' }}>
                {['Title', 'Company', 'Sector', 'Status', 'Exam', 'Posted', 'Actions'].map((h) => (
                  <th key={h} style={{ textAlign: 'left', padding: '12px 16px', fontSize: '0.72rem', fontWeight: 700, textTransform: 'uppercase', letterSpacing: '0.06em', color: '#64748b' }}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {filtered.map((listing, i) => {
                const sc = SECTOR_COLORS[listing.sector] || {}
                const stc = STATUS_COLORS[listing.status] || {}
                return (
                  <tr key={listing.id} style={{ borderBottom: i < filtered.length - 1 ? '1px solid rgba(51,65,85,0.5)' : 'none', background: i % 2 === 0 ? 'transparent' : 'rgba(255,255,255,0.02)' }}>
                    <td style={{ padding: '12px 16px', color: '#f1f5f9', fontWeight: 500, fontSize: '0.875rem', maxWidth: '200px' }}>
                      <div style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{listing.title}</div>
                    </td>
                    <td style={{ padding: '12px 16px', color: '#94a3b8', fontSize: '0.82rem' }}>{listing.companyName || '—'}</td>
                    <td style={{ padding: '12px 16px' }}>
                      <span style={{ fontSize: '0.7rem', fontFamily: 'var(--font-mono)', fontWeight: 700, textTransform: 'uppercase', letterSpacing: '0.05em', padding: '2px 8px', borderRadius: '999px', color: sc.color, background: sc.bg, border: `1px solid ${sc.color}` }}>
                        {listing.sector}
                      </span>
                    </td>
                    <td style={{ padding: '12px 16px' }}>
                      <span style={{ fontSize: '0.7rem', fontFamily: 'var(--font-mono)', fontWeight: 700, textTransform: 'uppercase', letterSpacing: '0.05em', padding: '2px 8px', borderRadius: '999px', color: stc.color, background: stc.bg, border: `1px solid ${stc.color}` }}>
                        {listing.status}
                      </span>
                    </td>
                    <td style={{ padding: '12px 16px', color: listing.hasExam ? '#fbbf24' : '#334155', fontSize: '0.85rem' }}>
                      {listing.hasExam ? '📝 Yes' : '—'}
                    </td>
                    <td style={{ padding: '12px 16px', color: '#64748b', fontSize: '0.78rem' }}>
                      {listing.createdAt ? new Date(listing.createdAt).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : '—'}
                    </td>
                    <td style={{ padding: '12px 16px' }}>
                      <button onClick={() => setConfirmDelete(listing)}
                        style={{ background: 'rgba(239,68,68,0.1)', border: '1px solid rgba(239,68,68,0.3)', borderRadius: '6px', color: '#ef4444', cursor: 'pointer', padding: '4px 12px', fontSize: '0.78rem', fontFamily: 'var(--font-body)', fontWeight: 600 }}>
                        Delete
                      </button>
                    </td>
                  </tr>
                )
              })}
              {filtered.length === 0 && (
                <tr><td colSpan="7" style={{ padding: '40px', textAlign: 'center', color: '#64748b' }}>No listings found.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      )}
    </AdminLayout>
  )
}
