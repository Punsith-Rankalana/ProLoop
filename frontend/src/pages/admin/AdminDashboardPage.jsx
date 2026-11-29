import { useEffect, useState } from 'react'
import AdminLayout from '../../components/AdminLayout'
import { getAdminStats } from '../../api/adminApi'

function StatCard({ label, value, icon, color = '#38bdf8', sub }) {
  return (
    <div style={{ background: '#1e293b', border: '1px solid #334155', borderRadius: '12px', padding: '20px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
        <span style={{ fontSize: '0.8rem', color: '#94a3b8', fontWeight: 600 }}>{label}</span>
        <span style={{ fontSize: '1.3rem' }}>{icon}</span>
      </div>
      <div style={{ fontFamily: 'var(--font-display)', fontSize: '2rem', fontWeight: 700, color, lineHeight: 1 }}>{value ?? '—'}</div>
      {sub && <div style={{ fontSize: '0.75rem', color: '#64748b' }}>{sub}</div>}
    </div>
  )
}

export default function AdminDashboardPage() {
  const [stats, setStats] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getAdminStats().then((r) => setStats(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  return (
    <AdminLayout title="Dashboard">
      {loading && <p style={{ color: '#64748b' }}>Loading…</p>}

      {stats && (
        <>
          <h2 style={{ fontSize: '0.8rem', fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: '0.08em', marginBottom: '16px' }}>
            Platform Overview
          </h2>

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(200px, 1fr))', gap: '16px', marginBottom: '32px' }}>
            <StatCard label="Total Users"      value={stats.totalUsers}        icon="👤" color="#38bdf8" />
            <StatCard label="Students"         value={stats.totalStudents}     icon="🎓" color="#818cf8" />
            <StatCard label="Freelancers"      value={stats.totalFreelancers}  icon="💼" color="#a78bfa" />
            <StatCard label="Companies"        value={stats.totalCompanies}    icon="🏢" color="#fb923c" />
          </div>

          <h2 style={{ fontSize: '0.8rem', fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: '0.08em', marginBottom: '16px' }}>
            Platform Activity
          </h2>

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(200px, 1fr))', gap: '16px' }}>
            <StatCard label="Total Listings"   value={stats.totalListings}     icon="📌" color="#34d399" sub={`${stats.openListings} open`} />
            <StatCard label="Applications"     value={stats.totalApplications} icon="📋" color="#fbbf24" />
            <StatCard label="Interviews"       value={stats.totalInterviews}   icon="📅" color="#60a5fa" />
            <StatCard label="Ratings"          value={stats.totalRatings}      icon="⭐" color="#f472b6" />
            <StatCard label="Exams"            value={stats.totalExams}        icon="📝" color="#c084fc" />
          </div>
        </>
      )}
    </AdminLayout>
  )
}
