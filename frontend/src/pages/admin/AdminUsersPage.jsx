import { useEffect, useState } from 'react'
import AdminLayout from '../../components/AdminLayout'
import { getAdminUsers, changeUserRole, deleteUser } from '../../api/adminApi'

const ROLES = ['STUDENT', 'FREELANCER', 'COMPANY', 'ADMIN']

const ROLE_COLORS = {
  STUDENT:    { color: '#818cf8', bg: 'rgba(129,140,248,0.12)' },
  FREELANCER: { color: '#a78bfa', bg: 'rgba(167,139,250,0.12)' },
  COMPANY:    { color: '#fb923c', bg: 'rgba(251,146,60,0.12)'  },
  ADMIN:      { color: '#ef4444', bg: 'rgba(239,68,68,0.12)'   },
}

function RolePill({ role }) {
  const c = ROLE_COLORS[role] || {}
  return (
    <span style={{ fontSize: '0.7rem', fontFamily: 'var(--font-mono)', fontWeight: 700, textTransform: 'uppercase', letterSpacing: '0.06em', padding: '2px 10px', borderRadius: '999px', color: c.color, background: c.bg, border: `1px solid ${c.color}` }}>
      {role}
    </span>
  )
}

export default function AdminUsersPage() {
  const [users, setUsers] = useState([])
  const [loading, setLoading] = useState(true)
  const [search, setSearch] = useState('')
  const [roleFilter, setRoleFilter] = useState('ALL')
  const [changingRole, setChangingRole] = useState(null)
  const [deleting, setDeleting] = useState(null)
  const [confirmDelete, setConfirmDelete] = useState(null)

  useEffect(() => {
    getAdminUsers().then((r) => setUsers(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  const handleRoleChange = async (userId, newRole) => {
    setChangingRole(userId)
    try {
      const res = await changeUserRole(userId, newRole)
      setUsers((prev) => prev.map((u) => u.id === userId ? res.data : u))
    } catch {} finally { setChangingRole(null) }
  }

  const handleDelete = async (userId) => {
    setDeleting(userId)
    try {
      await deleteUser(userId)
      setUsers((prev) => prev.filter((u) => u.id !== userId))
    } catch {} finally { setDeleting(null); setConfirmDelete(null) }
  }

  const q = search.trim().toLowerCase()
  const filtered = users.filter((u) => {
    const matchSearch = !q || u.name?.toLowerCase().includes(q) || u.email?.toLowerCase().includes(q)
    const matchRole = roleFilter === 'ALL' || u.role === roleFilter
    return matchSearch && matchRole
  })

  return (
    <AdminLayout title="Users">
      {/* Confirm delete modal */}
      {confirmDelete && (
        <div style={{ position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.6)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 200 }}>
          <div style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '12px', padding: '24px', maxWidth: '380px', width: '100%' }}>
            <h3 style={{ color: '#f1f5f9', fontFamily: 'var(--font-display)', marginBottom: '8px' }}>Delete user?</h3>
            <p style={{ color: '#94a3b8', fontSize: '0.875rem', marginBottom: '20px' }}>
              This will permanently delete <strong style={{ color: '#f1f5f9' }}>{confirmDelete.name}</strong> and cannot be undone.
            </p>
            <div style={{ display: 'flex', gap: '10px', justifyContent: 'flex-end' }}>
              <button onClick={() => setConfirmDelete(null)} style={{ background: 'none', border: '1px solid #334155', borderRadius: '6px', color: '#94a3b8', cursor: 'pointer', padding: '6px 16px', fontSize: '0.85rem', fontFamily: 'var(--font-body)' }}>Cancel</button>
              <button onClick={() => handleDelete(confirmDelete.id)} disabled={deleting === confirmDelete.id}
                style={{ background: '#ef4444', border: 'none', borderRadius: '6px', color: '#fff', cursor: 'pointer', padding: '6px 16px', fontSize: '0.85rem', fontFamily: 'var(--font-body)', fontWeight: 600 }}>
                {deleting === confirmDelete.id ? 'Deleting…' : 'Delete'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Filters */}
      <div style={{ display: 'flex', gap: '12px', marginBottom: '20px', flexWrap: 'wrap' }}>
        <input
          placeholder="Search name or email…"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '8px', color: '#f1f5f9', padding: '8px 14px', fontSize: '0.875rem', outline: 'none', minWidth: '240px' }}
        />
        <select
          value={roleFilter}
          onChange={(e) => setRoleFilter(e.target.value)}
          style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '8px', color: '#f1f5f9', padding: '8px 14px', fontSize: '0.875rem', outline: 'none', cursor: 'pointer' }}>
          <option value="ALL">All Roles</option>
          {ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
        </select>
        <span style={{ color: '#64748b', fontSize: '0.82rem', alignSelf: 'center' }}>{filtered.length} user{filtered.length !== 1 ? 's' : ''}</span>
      </div>

      {loading && <p style={{ color: '#64748b' }}>Loading…</p>}

      {/* Table */}
      {!loading && (
        <div style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '12px', overflow: 'hidden' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid #334155' }}>
                {['Name', 'Email', 'Role', 'Joined', 'Actions'].map((h) => (
                  <th key={h} style={{ textAlign: 'left', padding: '12px 16px', fontSize: '0.72rem', fontWeight: 700, textTransform: 'uppercase', letterSpacing: '0.06em', color: '#64748b' }}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {filtered.map((user, i) => (
                <tr key={user.id} style={{ borderBottom: i < filtered.length - 1 ? '1px solid #1e293b' : 'none', background: i % 2 === 0 ? 'transparent' : 'rgba(255,255,255,0.02)' }}>
                  <td style={{ padding: '12px 16px', color: '#f1f5f9', fontWeight: 500, fontSize: '0.875rem' }}>{user.name}</td>
                  <td style={{ padding: '12px 16px', color: '#94a3b8', fontSize: '0.82rem', fontFamily: 'var(--font-mono)' }}>{user.email}</td>
                  <td style={{ padding: '12px 16px' }}>
                    <select
                      value={user.role}
                      onChange={(e) => handleRoleChange(user.id, e.target.value)}
                      disabled={changingRole === user.id}
                      style={{ background: '#0f172a', border: '1px solid #334155', borderRadius: '6px', color: '#f1f5f9', padding: '4px 8px', fontSize: '0.78rem', cursor: 'pointer', outline: 'none', fontFamily: 'var(--font-mono)' }}>
                      {ROLES.map((r) => <option key={r} value={r}>{r}</option>)}
                    </select>
                  </td>
                  <td style={{ padding: '12px 16px', color: '#64748b', fontSize: '0.78rem' }}>
                    {user.createdAt ? new Date(user.createdAt).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : '—'}
                  </td>
                  <td style={{ padding: '12px 16px' }}>
                    <button onClick={() => setConfirmDelete(user)}
                      style={{ background: 'rgba(239,68,68,0.1)', border: '1px solid rgba(239,68,68,0.3)', borderRadius: '6px', color: '#ef4444', cursor: 'pointer', padding: '4px 12px', fontSize: '0.78rem', fontFamily: 'var(--font-body)', fontWeight: 600 }}>
                      Delete
                    </button>
                  </td>
                </tr>
              ))}
              {filtered.length === 0 && (
                <tr><td colSpan="5" style={{ padding: '40px', textAlign: 'center', color: '#64748b' }}>No users found.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      )}
    </AdminLayout>
  )
}
