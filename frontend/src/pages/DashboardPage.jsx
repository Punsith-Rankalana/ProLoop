import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { useAuth } from '../context/AuthContext'
import { getMyProfile } from '../api/profileApi'
import { getMyApplications } from '../api/applicationApi'
import { getMyListings, getOpenListings } from '../api/listingApi'

const SECTOR_COLORS = {
  JOB:         { color: 'var(--primary)',  bg: 'var(--primary-soft)' },
  INTERNSHIP:  { color: '#7a5200',         bg: '#FEF3DC' },
  FREELANCING: { color: '#5f3dc4',         bg: '#F3F0FF' },
}

export default function DashboardPage() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const isSeeker = user?.role !== 'COMPANY'

  const [profile, setProfile] = useState(null)
  const [applications, setApplications] = useState([])
  const [listings, setListings] = useState([])
  const [recentListings, setRecentListings] = useState([])

  useEffect(() => {
    getMyProfile().then((r) => setProfile(r.data)).catch(() => {})
    if (isSeeker) {
      getMyApplications().then((r) => setApplications(r.data)).catch(() => {})
      getOpenListings({ size: 5 }).then((r) => setRecentListings(r.data.items)).catch(() => {}) // only the 5 shown, not every open job
    } else {
      getMyListings().then((r) => setListings(r.data)).catch(() => {})
    }
  }, [])

  const stats = isSeeker ? [
    { label: 'Applications', value: applications.length, to: '/applications/my' },
    { label: 'Shortlisted',  value: applications.filter(a => a.status === 'SHORTLISTED').length, to: '/applications/my' },
  ] : [
    { label: 'Total Listings', value: listings.length, to: '/listings/my' },
    { label: 'Open',           value: listings.filter(l => l.status === 'OPEN').length, to: '/listings/my' },
  ]

  return (
    <>
      <Navbar />
      <div className="page-shell">
        {/* Left sidebar */}
        <div className="page-shell__left">
          <ProfileSidebar stats={stats} />
          <div className="card" style={{ marginTop: '8px' }}>
            <div className="sidebar-nav">
              {isSeeker ? (
                <>
                  <Link to="/listings"         className="sidebar-nav__item">
                    <span className="sidebar-nav__icon">🔍</span> Browse Listings
                  </Link>
                  <Link to="/applications/my"  className="sidebar-nav__item">
                    <span className="sidebar-nav__icon">📋</span> My Applications
                  </Link>
                  <Link to="/interviews/my"    className="sidebar-nav__item">
                    <span className="sidebar-nav__icon">📅</span> My Interviews
                  </Link>
                  <Link to="/exams/my"         className="sidebar-nav__item">
                    <span className="sidebar-nav__icon">📝</span> My Assessments
                  </Link>
                  <Link to="/ratings/my"       className="sidebar-nav__item">
                    <span className="sidebar-nav__icon">⭐</span> My Ratings
                  </Link>
                </>
              ) : (
                <>
                  <Link to="/listings/create"    className="sidebar-nav__item">
                    <span className="sidebar-nav__icon">➕</span> Post a Listing
                  </Link>
                  <Link to="/listings/my"        className="sidebar-nav__item">
                    <span className="sidebar-nav__icon">📌</span> Manage Listings
                  </Link>
                  <Link to="/interviews/company" className="sidebar-nav__item">
                    <span className="sidebar-nav__icon">📅</span> Interviews
                  </Link>
                </>
              )}
            </div>
          </div>
        </div>

        {/* Main feed */}
        <div>
          {/* Welcome banner */}
          <div className="card card__body" style={{ marginBottom: '8px', padding: '20px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
              <div>
                <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.15rem', fontWeight: 700 }}>
                  Welcome back, {user?.name?.split(' ')[0]} 👋
                </h2>
                <p style={{ fontSize: '0.875rem', color: 'var(--ink-muted)', marginTop: '4px' }}>
                  {isSeeker ? `${applications.length} application${applications.length !== 1 ? 's' : ''} · ${applications.filter(a => a.status === 'SHORTLISTED').length} shortlisted`
                            : `${listings.filter(l => l.status === 'OPEN').length} open listing${listings.filter(l => l.status === 'OPEN').length !== 1 ? 's' : ''}`}
                </p>
              </div>
              {isSeeker ? (
                <Link to="/listings" className="btn btn--primary">Find a role</Link>
              ) : (
                <Link to="/listings/create" className="btn btn--primary">Post a listing</Link>
              )}
            </div>
          </div>

          {/* Recent open listings for seekers */}
          {isSeeker && recentListings.length > 0 && (
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: '0.95rem', fontWeight: 700 }}>
                  New listings for you
                </h3>
                <Link to="/listings" style={{ fontSize: '0.82rem', fontWeight: 600 }}>See all</Link>
              </div>
              {recentListings.map((l) => {
                const c = SECTOR_COLORS[l.sector] || {}
                return (
                  <div key={l.id}
                    onClick={() => navigate(`/listings/${l.id}`)}
                    style={{ display: 'flex', gap: '12px', alignItems: 'flex-start', padding: '10px 0', borderBottom: '1px solid var(--border-light)', cursor: 'pointer' }}>
                    <div style={{ width: '40px', height: '40px', borderRadius: '6px', background: c.bg, color: c.color, display: 'flex', alignItems: 'center', justifyContent: 'center', fontWeight: 700, fontSize: '1rem', flexShrink: 0, border: '1px solid var(--border)' }}>
                      {l.companyName?.[0] ?? '?'}
                    </div>
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div style={{ fontWeight: 600, fontSize: '0.88rem', color: 'var(--ink)' }}>{l.title}</div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>{l.companyName}</div>
                      <div style={{ marginTop: '4px', display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                        <span className={`sector-pill sector-pill--${l.sector}`}>{l.sector}</span>
                        {l.hasExam && <span className="exam-badge">📝 Exam</span>}
                      </div>
                    </div>
                  </div>
                )
              })}
            </div>
          )}

          {/* Company listings summary */}
          {!isSeeker && listings.length > 0 && (
            <div className="card" style={{ padding: '16px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                <h3 style={{ fontFamily: 'var(--font-display)', fontSize: '0.95rem', fontWeight: 700 }}>
                  Your listings
                </h3>
                <Link to="/listings/my" style={{ fontSize: '0.82rem', fontWeight: 600 }}>Manage all</Link>
              </div>
              {listings.slice(0, 5).map((l) => (
                <div key={l.id}
                  onClick={() => navigate(`/listings/${l.id}/applications`)}
                  style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '8px 0', borderBottom: '1px solid var(--border-light)', cursor: 'pointer', gap: '12px' }}>
                  <div>
                    <div style={{ fontWeight: 600, fontSize: '0.88rem' }}>{l.title}</div>
                    <span className={`sector-pill sector-pill--${l.sector}`}>{l.sector}</span>
                  </div>
                  <span className={`status-badge status-badge--${l.status}`}>{l.status}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Right sidebar */}
        <div className="page-shell__right">
          <div className="card" style={{ padding: '16px' }}>
            <div style={{ fontFamily: 'var(--font-display)', fontWeight: 700, fontSize: '0.9rem', marginBottom: '12px' }}>
              Quick actions
            </div>
            {isSeeker ? (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                <Link to="/profile/seeker" className="btn btn--outline btn--full btn--sm">✏️ Edit Profile</Link>
                <Link to="/listings" className="btn btn--ghost btn--full btn--sm">🔍 Browse Jobs</Link>
                <Link to="/applications/my" className="btn btn--ghost btn--full btn--sm">📋 My Applications</Link>
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                <Link to="/listings/create" className="btn btn--primary btn--full btn--sm">➕ Post a Listing</Link>
                <Link to="/profile/company" className="btn btn--outline btn--full btn--sm">✏️ Edit Profile</Link>
                <Link to="/interviews/company" className="btn btn--ghost btn--full btn--sm">📅 View Interviews</Link>
              </div>
            )}
          </div>
        </div>
      </div>
    </>
  )
}