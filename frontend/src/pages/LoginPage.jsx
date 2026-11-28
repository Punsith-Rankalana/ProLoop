import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { login as loginApi } from '../api/authApi'
import { useAuth } from '../context/AuthContext'
import TrackPills from '../components/TrackPills'

export default function LoginPage() {
  const navigate = useNavigate()
  const { login } = useAuth()
  const [form, setForm] = useState({ email: '', password: '' })
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const set = (f) => (e) => setForm((p) => ({ ...p, [f]: e.target.value }))

  const handleSubmit = async () => {
    setError('')
    if (!form.email || !form.password) { setError('Please fill in all fields.'); return }
    setLoading(true)
    try {
      const res = await loginApi(form)
      login(res.data)
      navigate(res.data.role === 'ADMIN' ? '/admin' : '/dashboard')
    } catch (err) {
      setError(err.response?.data?.message || 'Invalid email or password.')
    } finally { setLoading(false) }
  }

  return (
    <div className="auth-wrap">
      <div className="auth-wrap__top">
        <span className="auth-wrap__brand">TrackPoint</span>
      </div>
      <div className="auth-wrap__body">
        <div className="auth-wrap__tagline">
          <h1>Find your track.<br />Build your future.</h1>
          <p>Connect with top companies across Jobs, Internships, and Freelance — all in one place.</p>
          <div style={{ marginTop: '32px' }}>
            <TrackPills />
          </div>
        </div>

        <div className="auth-card">
          <div className="auth-card__title">Sign in</div>
          <div className="auth-card__sub">Stay updated on your professional world</div>

          <div className="field">
            <label>Email</label>
            <input type="email" value={form.email} onChange={set('email')}
              placeholder="ada@example.com" autoFocus
              onKeyDown={(e) => e.key === 'Enter' && handleSubmit()} />
          </div>
          <div className="field">
            <label>Password</label>
            <input type="password" value={form.password} onChange={set('password')}
              placeholder="Your password"
              onKeyDown={(e) => e.key === 'Enter' && handleSubmit()} />
          </div>

          {error && <p className="error-msg">{error}</p>}

          <button className="btn btn--primary btn--full btn--lg" onClick={handleSubmit} disabled={loading}>
            {loading ? 'Signing in…' : 'Sign in'}
          </button>

          <div className="auth-divider">or</div>

          <div className="auth-card__footer">
            New to TrackPoint? <Link to="/register">Join now</Link>
          </div>
        </div>
      </div>
    </div>
  )
}