import { useEffect, useState } from 'react'
import { Inbox, User } from 'lucide-react'
import { api } from './api'
import { TRADES } from './constants'
import {
  Alert, BottomNav, Button, Card, Field, Input, Select, StatusLabel, Textarea, VerifiedMark,
} from './ui'
import VerificationCard from './VerificationCard'

const EMPTY_PROFILE = { trade: 'PLUMBER', area: '', bio: '', yearsExperience: 0 }

export default function ProviderDashboard() {
  const [tab, setTab] = useState('requests')
  const [profile, setProfile] = useState(EMPTY_PROFILE)
  const [hasProfile, setHasProfile] = useState(false)
  const [verified, setVerified] = useState(false)
  const [bookings, setBookings] = useState([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [message, setMessage] = useState('')
  const [formError, setFormError] = useState('')
  const [listError, setListError] = useState('')
  const [busyId, setBusyId] = useState(null)

  async function loadAll() {
    let exists = false
    try {
      try {
        const p = await api('/providers/me')
        setProfile({
          trade: p.trade,
          area: p.area,
          bio: p.bio ?? '',
          yearsExperience: p.yearsExperience ?? 0,
        })
        setVerified(p.verified)
        exists = true
      } catch (err) {
        if (err.status !== 404) throw err
      }
      setHasProfile(exists)
      setBookings(await api('/bookings/incoming'))
      setTab(exists ? 'requests' : 'profile')
    } catch {
      setListError("We couldn't load your dashboard. Refresh the page to try again.")
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadAll()
  }, [])

  const update = (e) => setProfile({ ...profile, [e.target.name]: e.target.value })

  async function saveProfile(e) {
    e.preventDefault()
    setFormError('')
    setMessage('')
    setSaving(true)
    try {
      const saved = await api('/providers/me', {
        method: 'PUT',
        body: { ...profile, yearsExperience: Number(profile.yearsExperience) },
      })
      setHasProfile(true)
      setVerified(saved.verified)
      setMessage('Profile saved.')
    } catch (err) {
      setFormError(
        err.status === 400
          ? 'Check the form. Add your area and enter experience between 0 and 60 years.'
          : "We couldn't save your profile. Try again."
      )
    } finally {
      setSaving(false)
    }
  }

  async function respond(id, action) {
    setListError('')
    setBusyId(id)
    try {
      await api(`/bookings/${id}/${action}`, { method: 'PATCH' })
    } catch (err) {
      setListError(
        err.status === 409
          ? 'This request has already changed. The job may be booked.'
          : "We couldn't update the request. Try again."
      )
    }
    try {
      setBookings(await api('/bookings/incoming'))
    } finally {
      setBusyId(null)
    }
  }

  if (loading) {
    return <p className="px-4 pt-6 text-center text-sm text-ink-muted">Loading...</p>
  }

  const pending = bookings.filter((b) => b.status === 'PENDING').length

  const NAV = [
    { id: 'requests', label: 'Requests', Icon: Inbox, count: pending },
    { id: 'profile', label: 'Profile', Icon: User },
  ]

  return (
    <>
      <main className="mx-auto max-w-lg space-y-4 px-4 pb-28 pt-6">
        {tab === 'profile' && (
          <section className="space-y-4">
            <div className="flex items-center justify-between gap-3">
              <h2 className="text-2xl font-semibold tracking-tight">Your profile</h2>
                           {verified ? (
                <VerifiedMark />
              ) : (
                <span className="text-sm text-ink-muted">Not verified</span>
              )}
            </div>

            {!hasProfile && (
              <Alert tone="info">Finish your profile so customers can find and book you.</Alert>
            )}

            <Card>
              <form onSubmit={saveProfile} className="space-y-4">
                <Field label="Trade">
                  <Select name="trade" value={profile.trade} onChange={update}>
                    {TRADES.map((t) => (
                      <option key={t.value} value={t.value}>{t.label}</option>
                    ))}
                  </Select>
                </Field>
                <Field label="Area you cover">
                  <Input
                    name="area"
                    value={profile.area}
                    onChange={update}
                    placeholder="e.g. Midrand, Gauteng"
                    required
                  />
                </Field>
                <Field label="About you">
                  <Textarea
                    name="bio"
                    value={profile.bio}
                    onChange={update}
                    maxLength={1000}
                    rows={3}
                    placeholder="Your work, your tools, how you quote"
                  />
                </Field>
                <Field label="Years of experience">
                  <Input
                    name="yearsExperience"
                    type="number"
                    min="0"
                    max="60"
                    value={profile.yearsExperience}
                    onChange={update}
                  />
                </Field>

                {message && <Alert tone="success">{message}</Alert>}
                {formError && <Alert>{formError}</Alert>}

                <Button type="submit" disabled={saving} className="w-full">
                  {saving ? 'Saving...' : 'Save profile'}
                </Button>
              </form>
            </Card>
          </section>
        )}

        {tab === 'profile' && (
          <VerificationCard hasProfile={hasProfile} verified={verified} />
        )}

        {tab === 'requests' && (
          <section className="space-y-4">
            <h2 className="text-2xl font-semibold tracking-tight">Booking requests</h2>
            {listError && <Alert>{listError}</Alert>}

            {bookings.length === 0 && (
              <Card>
                <p className="text-center text-ink-muted">
                  No requests yet. Customers who book you appear here.
                </p>
              </Card>
            )}

            <ul className="space-y-3">
              {bookings.map((b) => (
                <li key={b.id}>
                  <Card>
                    <div className="flex items-start justify-between gap-3">
                      <h3 className="text-base font-semibold">{b.jobTitle}</h3>
                      <StatusLabel status={b.status} />
                    </div>
                    <p className="mt-1 text-sm text-ink-muted">
                      {b.jobArea} · from {b.customerName} ·{' '}
                      {new Date(b.createdAt).toLocaleDateString('en-ZA')}
                    </p>
                    <p className="mt-3 text-sm leading-6">{b.jobDescription}</p>
                    {b.message && (
                      <p className="mt-2 text-sm italic text-ink-muted">“{b.message}”</p>
                    )}

                    {b.jobPhotoUrls?.length > 0 && (
                      <div className="mt-3 grid grid-cols-4 gap-2">
                        {b.jobPhotoUrls.map((url) => (
                          <a key={url} href={url} target="_blank" rel="noreferrer">
                            <img
                              src={url}
                              alt="Photo of the problem"
                              loading="lazy"
                              className="aspect-square w-full rounded-small border border-line object-cover"
                            />
                          </a>
                        ))}
                      </div>
                    )}

                    {b.status === 'PENDING' && (
                      <div className="mt-4 grid grid-cols-2 gap-3">
                        <Button disabled={busyId === b.id} onClick={() => respond(b.id, 'accept')}>
                          Accept
                        </Button>
                        <Button
                          variant="danger"
                          disabled={busyId === b.id}
                          onClick={() => respond(b.id, 'decline')}
                        >
                          Decline
                        </Button>
                      </div>
                    )}
                  </Card>
                </li>
              ))}
            </ul>
          </section>
        )}
      </main>

      <BottomNav items={NAV} active={tab} onChange={setTab} />
    </>
  )
}