import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { register } from '../api/authApi'
import { useAuth } from '../context/AuthContext'

const ROLES = [
  { value: 'STUDENT',    label: 'Student',    emoji: '🎓' },
  { value: 'FREELANCER', label: 'Freelancer', emoji: '💼' },
  { value: 'COMPANY',    label: 'Company',    emoji: '🏢' },
]

export default function RegisterPage() {
  const navigate = useNavigate()
  const { login } = useAuth()
  const [form, setForm] = useState({ name: '', email: '', password: '', role: 'STUDENT' })
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const set = (f) => (e) => setForm((p) => ({ ...p, [f]: e.target.value }))

  const handleSubmit = async () => {
    setError('')
    if (!form.name || !form.email || !form.password) { setError('Please fill in all fields.'); return }
    setLoading(true)
    try {
      const res = await register(form)
      login(res.data)
      navigate(res.data.role === 'ADMIN' ? '/admin' : '/dashboard')
    } catch (err) {
      setError(err.response?.data?.message || 'Registration failed.')
    } finally { setLoading(false) }
  }

  return (
    <div className="auth-wrap">
      <div className="auth-wrap__top">
        <span className="auth-wrap__brand">TrackPoint</span>
      </div>
      <div className="auth-wrap__body" style={{ alignItems: 'flex-start', paddingTop: '48px' }}>
        <div className="auth-card" style={{ maxWidth: '480px' }}>
          <div className="auth-card__title">Join TrackPoint</div>
          <div className="auth-card__sub">Make the most of your professional life</div>

          <div style={{ marginBottom: '16px' }}>
            <label style={{ fontSize: '0.82rem', fontWeight: 600, display: 'block', marginBottom: '8px' }}>
              I am joining as…
            </label>
            <div className="role-selector">
              {ROLES.map((r) => (
                <div
                  key={r.value}
                  className={`role-option${form.role === r.value ? ' role-option--active' : ''}`}
                  onClick={() => setForm((p) => ({ ...p, role: r.value }))}
                >
                  <span className="role-option__emoji">{r.emoji}</span>
                  <span className="role-option__label">{r.label}</span>
                </div>
              ))}
            </div>
          </div>

          <div className="field">
            <label>Full Name</label>
            <input value={form.name} onChange={set('name')} placeholder="Ada Lovelace" autoFocus />
          </div>
          <div className="field">
            <label>Email</label>
            <input type="email" value={form.email} onChange={set('email')} placeholder="ada@example.com" />
          </div>
          <div className="field">
            <label>Password</label>
            <input type="password" value={form.password} onChange={set('password')} placeholder="Min. 8 characters" />
          </div>

          {error && <p className="error-msg">{error}</p>}

          <button className="btn btn--primary btn--full btn--lg" onClick={handleSubmit} disabled={loading}>
            {loading ? 'Creating account…' : 'Agree & Join'}
          </button>

          <div className="auth-card__footer">
            Already on TrackPoint? <Link to="/login">Sign in</Link>
          </div>
        </div>
      </div>
    </div>
  )
}