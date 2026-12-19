import { useEffect, useState } from 'react'
import { LogOut } from 'lucide-react'
import { api, getToken, setToken } from './api'
import CustomerDashboard from './CustomerDashboard'
import ProviderDashboard from './ProviderDashboard'
import { Alert, Button, Card, Field, IconButton, Input, Select } from './ui'
import AdminDashboard from './AdminDashboard'

const ERRORS = {
  400: 'Check your details. Use a valid email and a password with at least 8 characters.',
  401: "That email and password don't match. Try again.",
  409: 'An account with that email already exists. Log in instead.',
}

export default function App() {
  const [me, setMe] = useState(null)
  const [mode, setMode] = useState('login')
  const [form, setForm] = useState({ fullName: '', email: '', password: '', role: 'CUSTOMER' })
  const [error, setError] = useState(() => sessionStorage.getItem('fixr_notice') ?? '')
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    if (getToken()) {
      api('/me').then(setMe).catch(() => setToken(null))
    }
  }, [])

  const update = (e) => setForm({ ...form, [e.target.name]: e.target.value })

  async function submit(e) {
    sessionStorage.removeItem('fixr_notice')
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
      setError(ERRORS[err.status] || 'Something went wrong on our side. Try again in a moment.')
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
      <div className="min-h-screen">
        <header className="sticky top-0 z-10 border-b border-line bg-surface">
          <div className="mx-auto flex h-14 max-w-lg items-center justify-between gap-3 px-4">
            <span className="text-xl font-semibold tracking-tight">Fixr</span>
            <div className="flex min-w-0 items-center gap-3">
              <span className="truncate text-xs text-ink-muted">{me.email}</span>
              <IconButton label="Log out" onClick={logout}>
                <LogOut className="size-5" aria-hidden="true" />
              </IconButton>
            </div>
          </div>
        </header>
                {me.role === 'ADMIN' ? (
          <AdminDashboard />
        ) : me.role === 'CUSTOMER' ? (
          <CustomerDashboard />
        ) : (
          <ProviderDashboard />
        )}
      </div>
    )
  }

  return (
    <div className="min-h-screen">
      <div className="mx-auto flex min-h-screen max-w-md flex-col justify-center px-4 py-10">
        <div className="mb-8 text-center">
          <h1 className="text-4xl font-semibold tracking-tight">Fixr</h1>
          <p className="mt-2 text-ink-muted">Find a trusted tradesperson near you.</p>
        </div>

        <Card className="p-5">
          <form onSubmit={submit} className="space-y-4">
            <h2 className="text-xl font-semibold tracking-tight">
              {mode === 'login' ? 'Log in' : 'Create your account'}
            </h2>

            {mode === 'register' && (
              <>
                <Field label="Full name">
                  <Input name="fullName" value={form.fullName} onChange={update} required />
                </Field>
                <Field label="I'm signing up as">
                  <Select name="role" value={form.role} onChange={update}>
                    <option value="CUSTOMER">Customer: I need a job done</option>
                    <option value="PROVIDER">Provider: I offer a trade</option>
                  </Select>
                </Field>
              </>
            )}

            <Field label="Email">
              <Input name="email" type="email" value={form.email} onChange={update} required />
            </Field>
            <Field label="Password">
              <Input
                name="password"
                type="password"
                value={form.password}
                onChange={update}
                minLength={mode === 'register' ? 8 : undefined}
                required
              />
            </Field>

            {error && <Alert>{error}</Alert>}

            <Button type="submit" disabled={loading} className="w-full">
              {loading ? 'One moment...' : mode === 'login' ? 'Log in' : 'Create account'}
            </Button>
            <Button
              type="button"
              variant="link"
              className="w-full"
              onClick={() => {
                setMode(mode === 'login' ? 'register' : 'login')
                setError('')
              }}
            >
              {mode === 'login' ? 'New to Fixr? Create an account' : 'Have an account? Log in'}
            </Button>
          </form>
        </Card>
      </div>
    </div>
  )
}