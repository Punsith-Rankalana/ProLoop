import { useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

export default function ProfileSidebar({ stats = [] }) {
  const { user } = useAuth()
  const navigate = useNavigate()
  const profilePath = user?.role === 'COMPANY' ? '/profile/company' : '/profile/seeker'

  return (
    <div className="card" style={{ overflow: 'hidden' }}>
      <div className="profile-card__cover" />
      <div className="profile-card__body">
        <div className="profile-card__avatar">
          {user?.name?.[0]?.toUpperCase() ?? '?'}
        </div>
        <div className="profile-card__name">{user?.name}</div>
        <div className="profile-card__tagline">{
          user?.role === 'COMPANY' ? 'Company Account'
          : user?.role === 'FREELANCER' ? 'Freelancer'
          : 'Student / Job Seeker'
        }</div>

        {stats.length > 0 && (
          <div className="profile-card__stats">
            {stats.map((s) => (
              <div key={s.label} className="profile-card__stat" onClick={() => s.to && navigate(s.to)}>
                <span className="profile-card__stat-label">{s.label}</span>
                <span className="profile-card__stat-value">{s.value}</span>
              </div>
            ))}
          </div>
        )}

        <div className="profile-card__cta">
          <button className="btn btn--outline btn--full btn--sm" onClick={() => navigate(profilePath)}>
            View Profile
          </button>
        </div>
      </div>
    </div>
  )
}