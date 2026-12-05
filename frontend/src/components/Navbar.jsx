import { Link, useNavigate, useLocation } from 'react-router-dom'
import { useState } from 'react'
import { useAuth } from '../context/AuthContext'
import NotificationBell from './NotificationBell'

const SEEKER_NAV = [
  { label: 'Home',         icon: '🏠', to: '/dashboard' },
  { label: 'Browse',       icon: '🔍', to: '/listings' },
  { label: 'Assistant',    icon: '💬', to: '/chat' },
  { label: 'My CVs',       icon: '📄', to: '/cv' },
  { label: 'Applications', icon: '📋', to: '/applications/my' },
  { label: 'Interviews',   icon: '📅', to: '/interviews/my' },
  { label: 'Assessments',  icon: '📝', to: '/exams/my' },
  { label: 'Ratings',      icon: '⭐', to: '/ratings/my' },
]

const COMPANY_NAV = [
  { label: 'Home',       icon: '🏠', to: '/dashboard' },
  { label: 'Listings',   icon: '📌', to: '/listings/my' },
  { label: 'Interviews', icon: '📅', to: '/interviews/company' },
]

export default function Navbar() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  const navItems = user?.role === 'COMPANY' ? COMPANY_NAV : SEEKER_NAV
  const [query, setQuery] = useState('')

  const handleLogout = () => { logout(); navigate('/login') }

  const handleSearch = (e) => {
    if (e.key === 'Enter' && query.trim()) {
      navigate(`/listings?q=${encodeURIComponent(query.trim())}`)
    }
  }

  return (
    <nav className="navbar">
      <div className="navbar__inner">
        <Link to="/dashboard" className="navbar__brand">ProLoop</Link>

        <div className="navbar__search">
          <span style={{ color: 'var(--ink-muted)', fontSize: '0.9rem' }}>🔎</span>
          <input
            placeholder="Search jobs, companies, skills…"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={handleSearch}
          />
        </div>

        {user && (
          <div className="navbar__nav">
            {navItems.map((item) => (
              <Link
                key={item.to}
                to={item.to}
                className={`navbar__nav-item${location.pathname.startsWith(item.to) && item.to !== '/dashboard' ? ' active' : location.pathname === item.to ? ' active' : ''}`}
              >
                <span className="navbar__nav-icon">{item.icon}</span>
                {item.label}
              </Link>
            ))}
          </div>
        )}

        <div className="navbar__actions">
          {user && (
            <>
              <NotificationBell />
              <div
                className="navbar__avatar"
                title={user.name}
                onClick={() => navigate(user.role === 'COMPANY' ? '/profile/company' : '/profile/seeker')}
              >
                {user.name?.[0]?.toUpperCase() ?? '?'}
              </div>
              <button className="btn btn--sm btn--ghost" onClick={handleLogout}>Sign out</button>
            </>
          )}
        </div>
      </div>
    </nav>
  )
}