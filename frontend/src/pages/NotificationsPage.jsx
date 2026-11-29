import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Navbar from '../components/Navbar'
import ProfileSidebar from '../components/ProfileSidebar'
import { getNotifications, markRead, markAllRead } from '../api/notificationApi'

const TYPE_ICONS = {
  APPLICATION_RECEIVED:    '📥',
  APPLICATION_SHORTLISTED: '🎉',
  APPLICATION_REJECTED:    '📋',
  INTERVIEW_SCHEDULED:     '📅',
  INTERVIEW_RESCHEDULED:   '🔄',
  INTERVIEW_CANCELLED:     '❌',
  RATING_RECEIVED:         '⭐',
  EXAM_SUBMITTED:          '📝',
}

function timeAgo(iso) {
  if (!iso) return ''
  const diff = Math.floor((Date.now() - new Date(iso).getTime()) / 1000)
  if (diff < 60) return 'just now'
  if (diff < 3600) return `${Math.floor(diff / 60)}m ago`
  if (diff < 86400) return `${Math.floor(diff / 3600)}h ago`
  return `${Math.floor(diff / 86400)}d ago`
}

export default function NotificationsPage() {
  const navigate = useNavigate()
  const [notifications, setNotifications] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getNotifications().then((r) => setNotifications(r.data)).catch(() => {}).finally(() => setLoading(false))
  }, [])

  const handleClick = async (n) => {
    if (!n.read) {
      await markRead(n.id).catch(() => {})
      setNotifications((prev) => prev.map((x) => x.id === n.id ? { ...x, read: true } : x))
    }
    if (n.link) navigate(n.link)
  }

  const handleMarkAllRead = async () => {
    await markAllRead().catch(() => {})
    setNotifications((prev) => prev.map((n) => ({ ...n, read: true })))
  }

  const unreadCount = notifications.filter((n) => !n.read).length

  return (
    <>
      <Navbar />
      <div className="page-shell page-shell--wide">
        <div className="page-shell__left"><ProfileSidebar /></div>
        <div>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
            <h2 style={{ fontFamily: 'var(--font-display)', fontSize: '1.1rem', fontWeight: 700 }}>
              Notifications {unreadCount > 0 && <span style={{ color: 'var(--primary)', fontSize: '0.9rem' }}>· {unreadCount} new</span>}
            </h2>
            {unreadCount > 0 && (
              <button className="btn btn--ghost btn--sm" onClick={handleMarkAllRead}>Mark all as read</button>
            )}
          </div>

          {loading && <p style={{ color: 'var(--ink-muted)' }}>Loading…</p>}

          {!loading && notifications.length === 0 && (
            <div className="card" style={{ padding: '48px', textAlign: 'center' }}>
              <p style={{ color: 'var(--ink-muted)' }}>You're all caught up!</p>
            </div>
          )}

          <div className="card" style={{ overflow: 'hidden' }}>
            {notifications.map((n, i) => (
              <div
                key={n.id}
                onClick={() => handleClick(n)}
                style={{
                  display: 'flex', alignItems: 'flex-start', gap: '12px',
                  padding: '14px 16px',
                  background: n.read ? 'var(--surface)' : 'var(--primary-soft)',
                  borderBottom: i < notifications.length - 1 ? '1px solid var(--border-light)' : 'none',
                  cursor: n.link ? 'pointer' : 'default',
                  transition: 'background 0.15s',
                }}
                onMouseEnter={(e) => { if (n.link) e.currentTarget.style.background = n.read ? 'var(--bg)' : '#ddeef8' }}
                onMouseLeave={(e) => { e.currentTarget.style.background = n.read ? 'var(--surface)' : 'var(--primary-soft)' }}
              >
                <span style={{ fontSize: '1.4rem', flexShrink: 0, marginTop: '2px' }}>
                  {TYPE_ICONS[n.type] ?? '🔔'}
                </span>
                <div style={{ flex: 1, minWidth: 0 }}>
                  <p style={{ fontSize: '0.875rem', lineHeight: 1.5, color: 'var(--ink)', fontWeight: n.read ? 400 : 600, margin: 0 }}>
                    {n.message}
                  </p>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginTop: '4px' }}>
                    <span style={{ fontSize: '0.72rem', color: 'var(--ink-light)', fontFamily: 'var(--font-mono)' }}>
                      {timeAgo(n.createdAt)}
                    </span>
                    {n.link && <span style={{ fontSize: '0.72rem', color: 'var(--primary)', fontWeight: 600 }}>View →</span>}
                  </div>
                </div>
                {!n.read && (
                  <div style={{ width: '8px', height: '8px', borderRadius: '50%', background: 'var(--primary)', flexShrink: 0, marginTop: '6px' }} />
                )}
              </div>
            ))}
          </div>
        </div>
      </div>
    </>
  )
}