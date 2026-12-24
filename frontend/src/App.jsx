import { useCallback, useEffect, useState } from 'react'
import { api, getToken, setToken } from './api'
import AuthScreen from './AuthScreen'
import BrandMark from './BrandMark'
import CustomerDashboard from './CustomerDashboard'
import ProviderDashboard from './ProviderDashboard'
import StartupSplash from './StartupSplash'
import { introPending, markIntroSeen } from './intro'

const ERRORS = {
  400: 'Check your details. Use a valid email and a password with at least 8 characters.',
  401: "That email and password don't match. Try again.",
  409: 'An account with that email already exists. Log in instead.',
}

/* Quiet branded wait while an existing tab session is checked. */
function BootScreen() {
  return (
    <div className="grid min-h-dvh place-items-center bg-canvas px-6 text-ink">
      <div className="flex flex-col items-center gap-3">
        <span className="grid size-14 place-items-center rounded-md bg-ink text-white">
          <BrandMark className="size-8" />
        </span>
        <p role="status" className="text-sm text-ink-muted">
          Opening your workspace…
        </p>
      </div>
    </div>
  )
}

export default function App() {
  const [me, setMe] = useState(null)
  const [mode, setMode] = useState('login')
  const [form, setForm] = useState({ fullName: '', email: '', password: '', role: 'CUSTOMER' })
  const [showPassword, setShowPassword] = useState(false)
  const [notice, setNotice] = useState(() => sessionStorage.getItem('fixr_notice') ?? '')
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [sessionExpired, setSessionExpired] = useState(false)
  const [checking, setChecking] = useState(() => Boolean(getToken()))
  const [showIntro, setShowIntro] = useState(() =>
    introPending({ hasToken: Boolean(getToken()) })
  )

  useEffect(() => {
    sessionStorage.removeItem('fixr_notice')
    const onSessionExpired = () => {
      setToken(null)
      setMe(null)
      setSessionExpired(true)
    }
    window.addEventListener('fixr:session-expired', onSessionExpired)
    if (getToken()) {
      api('/me')
        .then(setMe)
        .catch(() => setToken(null))
        .finally(() => setChecking(false))
    }
    return () => window.removeEventListener('fixr:session-expired', onSessionExpired)
  }, [])

  /* A display name saved anywhere in the app refreshes `me` so the header and
   * every card show the new name without a logout. */
  useEffect(() => {
    const onMeUpdated = () => {
      api('/me').then(setMe).catch(() => null)
    }
    window.addEventListener('fixr:me-updated', onMeUpdated)
    return () => window.removeEventListener('fixr:me-updated', onMeUpdated)
  }, [])

  const finishIntro = useCallback(() => {
    markIntroSeen()
    setShowIntro(false)
  }, [])

  function update(e) {
    setForm({ ...form, [e.target.name]: e.target.value })
    if (error) setError('')
    if (notice) setNotice('')
  }

  function changeRole(role) {
    setForm((current) => ({ ...current, role }))
    if (error) setError('')
    if (notice) setNotice('')
  }

  function changeMode(next) {
    if (next === mode) return
    setMode(next)
    setError('')
    setNotice('')
  }

  async function submit(e) {
    e.preventDefault()
    if (loading) return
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
      setSessionExpired(false)
      setMe(await api('/me'))
    } catch (err) {
      setError(ERRORS[err.status] || 'Something went wrong on our side. Try again in a moment.')
    } finally {
      setLoading(false)
    }
  }

  function logout() {
    setToken(null)
    setMe(null)
  }

  let content
  if (checking) {
    content = <BootScreen />
  } else if (me) {
    if (me.role === 'ADMIN') content = (
      <div className="grid min-h-dvh place-items-center bg-canvas px-6 text-ink">
        <div className="w-full max-w-md rounded-md border border-line bg-surface p-6 text-center">
          <h1 className="text-xl font-semibold">Admin UI is disabled</h1>
          <p className="mt-2 text-sm leading-6 text-ink-muted">
            Fixr now supports Customer and Provider accounts. For help, use WhatsApp support.
          </p>
          <button type="button" onClick={logout} className="mt-4 min-h-12 rounded-md border border-line px-4 text-sm font-medium">
            Log out
          </button>
        </div>
      </div>
    )
    /* Keyed by user id so a logout/account switch remounts the dashboard and
     * clears every per-user state (notifications, badges, bookings) at once. */
    else if (me.role === 'CUSTOMER') content = <CustomerDashboard key={me.id ?? me.email} me={me} onLogout={logout} />
    else content = <ProviderDashboard key={me.id ?? me.email} me={me} onLogout={logout} />
  } else {
    content = (
      <AuthScreen
        mode={mode}
        onModeChange={changeMode}
        form={form}
        onChange={update}
        onRoleChange={changeRole}
        onSubmit={submit}
        loading={loading}
        error={error}
        notice={notice}
        expired={sessionExpired}
        onDismissExpired={() => setSessionExpired(false)}
        showPassword={showPassword}
        onTogglePassword={() => setShowPassword((value) => !value)}
        onReplayIntro={() => setShowIntro(true)}
      />
    )
  }

  return (
    <>
      {content}
      {showIntro && <StartupSplash onDone={finishIntro} />}
    </>
  )
}
