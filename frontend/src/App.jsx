import { useEffect, useState } from 'react'
import { api, getToken, setToken } from './api'

const ERRORS = {
  400: 'Please check the form. The email must be valid and the password at least 8 characters.',
  401: 'Invalid email or password.',
  409: 'That email is already registered.',
}

export default function App() {
  const [me, setMe] = useState(null)
  const [mode, setMode] = useState('login')
  const [form, setForm] = useState({ fullName: '', email: '', password: '', role: 'CUSTOMER' })
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    if (getToken()) {
      api('/me').then(setMe).catch(() => setToken(null))
    }
  }, [])

  const update = (e) => setForm({ ...form, [e.target.name]: e.target.value })

  async function submit(e) {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      if (mode === 'register') {
        await api('/auth/register', { method: 'POST', body: form })
      }
      const res = await api('/auth/login', {
        method: 'POST',
        body: { email: form.email, password: form.password },
      })
      setToken(res.token)
      setMe(await api('/me'))
    } catch (err) {
      setError(ERRORS[err.status] || 'Something went wrong. Please try again.')
    } finally {
      setLoading(false)
    }
  }

  function logout() {
    setToken(null)
    setMe(null)
  }

  if (me) {
    return (
      <div>
        <h1>Fixr</h1>
        <p>Logged in as <strong>{me.email}</strong> ({me.role})</p>
        <button onClick={logout}>Log out</button>
      </div>
    )
  }

  return (
    <div>
      <h1>Fixr</h1>
      <form onSubmit={submit}>
        <h2>{mode === 'login' ? 'Log in' : 'Create account'}</h2>

        {mode === 'register' && (
          <>
            <label>
              Full name
              <input name="fullName" value={form.fullName} onChange={update} required />
            </label>
            <label>
              I am a
              <select name="role" value={form.role} onChange={update}>
                <option value="CUSTOMER">Customer (I need a job done)</option>
                <option value="PROVIDER">Provider (I offer a trade)</option>
              </select>
            </label>
          </>
        )}

        <label>
          Email
          <input name="email" type="email" value={form.email} onChange={update} required />
        </label>
        <label>
          Password
          <input
            name="password"
            type="password"
            value={form.password}
            onChange={update}
            minLength={mode === 'register' ? 8 : undefined}
            required
          />
        </label>

        {error && <p className="error">{error}</p>}

        <button disabled={loading}>
          {loading ? 'Please wait...' : mode === 'login' ? 'Log in' : 'Create account'}
        </button>
        <button
          type="button"
          className="link"
          onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError('') }}
        >
          {mode === 'login' ? 'New here? Create an account' : 'Have an account? Log in'}
        </button>
      </form>
    </div>
  )
}