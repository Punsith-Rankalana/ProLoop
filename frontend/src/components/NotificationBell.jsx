import { useEffect, useState, useCallback } from 'react'
import { useNavigate } from 'react-router-dom'
import { getUnreadCount } from '../api/notificationApi'

export default function NotificationBell() {
  const navigate = useNavigate()
  const [count, setCount] = useState(0)

  const poll = useCallback(() => {
    getUnreadCount().then((res) => setCount(res.data.count ?? 0)).catch(() => {})
  }, [])

  useEffect(() => {
    poll()
    const interval = setInterval(poll, 30_000)
    return () => clearInterval(interval)
  }, [poll])

  return (
    <button onClick={() => navigate('/notifications')} className="notif-bell"
      style={{ background: 'none', border: 'none', cursor: 'pointer', padding: '6px', display: 'flex', alignItems: 'center', color: 'var(--ink-muted)', fontSize: '1.25rem', lineHeight: 1 }}
      title="Notifications">
      🔔
      {count > 0 && (
        <span style={{ position: 'absolute', top: '0', right: '0', background: 'var(--danger)', color: '#fff', fontFamily: 'var(--font-mono)', fontSize: '0.6rem', fontWeight: 700, borderRadius: '999px', minWidth: '16px', height: '16px', display: 'flex', alignItems: 'center', justifyContent: 'center', padding: '0 3px', lineHeight: 1 }}>
          {count > 99 ? '99+' : count}
        </span>
      )}
    </button>
  )
}