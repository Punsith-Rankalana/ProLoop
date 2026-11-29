import { Link, useNavigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

const NAV = [
  { label: 'Dashboard',  icon: '📊', to: '/admin' },
  { label: 'Users',      icon: '👥', to: '/admin/users' },
  { label: 'Listings',   icon: '📌', to: '/admin/listings' },
]

export default function AdminLayout({ children, title }) {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  const handleLogout = () => { logout(); navigate('/login') }

  return (
    <div style={{ minHeight: '100vh', display: 'flex', flexDirection: 'column', background: '#0f172a' }}>
      {/* Top bar */}
      <header style={{ background: '#1e293b', borderBottom: '1px solid #334155', height: '52px', display: 'flex', alignItems: 'center', padding: '0 24px', justifyContent: 'space-between', flexShrink: 0 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          <Link to="/admin" style={{ fontFamily: 'var(--font-display)', fontSize: '1.2rem', fontWeight: 800, color: '#38bdf8', textDecoration: 'none', letterSpacing: '-0.03em' }}>
            TrackPoint
          </Link>
          <span style={{ fontSize: '0.7rem', fontFamily: 'var(--font-mono)', fontWeight: 700, background: '#ef4444', color: '#fff', borderRadius: '4px', padding: '2px 8px', textTransform: 'uppercase', letterSpacing: '0.06em' }}>
            Admin
          </span>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
          <span style={{ fontSize: '0.82rem', color: '#94a3b8' }}>{user?.name}</span>
          <Link to="/dashboard" style={{ fontSize: '0.8rem', color: '#38bdf8', textDecoration: 'none' }}>← Main site</Link>
          <button onClick={handleLogout}
            style={{ background: 'none', border: '1px solid #334155', borderRadius: '6px', color: '#94a3b8', cursor: 'pointer', padding: '4px 12px', fontSize: '0.8rem', fontFamily: 'var(--font-body)' }}>
            Sign out
          </button>
        </div>
      </header>

      <div style={{ display: 'flex', flex: 1 }}>
        {/* Sidebar */}
        <aside style={{ width: '220px', background: '#1e293b', borderRight: '1px solid #334155', padding: '20px 0', flexShrink: 0 }}>
          {NAV.map((item) => {
            const active = item.to === '/admin'
              ? location.pathname === '/admin'
              : location.pathname.startsWith(item.to)
            return (
              <Link key={item.to} to={item.to}
                style={{ display: 'flex', alignItems: 'center', gap: '10px', padding: '10px 20px', textDecoration: 'none', fontSize: '0.875rem', fontWeight: active ? 700 : 400, color: active ? '#f1f5f9' : '#94a3b8', background: active ? 'rgba(56,189,248,0.1)' : 'transparent', borderLeft: active ? '3px solid #38bdf8' : '3px solid transparent', transition: 'all 0.1s' }}>
                <span>{item.icon}</span>
                {item.label}
              </Link>
            )
          })}
        </aside>

        {/* Main content */}
        <main style={{ flex: 1, padding: '32px', overflow: 'auto' }}>
          {title && (
            <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '1.4rem', fontWeight: 700, color: '#f1f5f9', marginBottom: '24px' }}>
              {title}
            </h1>
          )}
          {children}
        </main>
      </div>
    </div>
  )
}
