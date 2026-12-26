import { useCallback, useEffect, useRef, useState } from 'react'
import { Briefcase, House, Inbox, User } from 'lucide-react'
import { api, apiUrl, getToken } from './api'
import AppShell from './AppShell'
import ChatView from './ChatView'
import DisplayNameEditor from './DisplayNameEditor'
import { RADII, TRADES } from './constants'
import { tradeMeta } from './tradeMeta'
import {
  BOOKING_STATUS,
  directionsUrl,
  distanceText,
  formatCurrency,
  formatDate,
  sentenceCase,
  titleCase,
} from './format'
import { useChatRoute, useDelayedLoading, usePolling } from './hooks'
import LocationControl from './LocationControl'
import OpenJobs from './OpenJobs'
import { JobPhotoSection } from './photos'
import ProviderBookingActions from './ProviderBookingActions'
import AgreedPriceEditor from './AgreedPriceEditor'
import ProviderHome from './ProviderHome'
import VerifiedProBadge from './VerifiedProBadge'
import Verification from './Verification'
import { ProviderPreviousJobs } from './PreviousJobs'
import { bookingAction, summarizeProviderActions } from './actionState'
import {
  JobCardSkeleton, LoadingRegion, PageHeaderSkeleton, SkeletonList,
} from './Skeletons'
import {
  ActionDot, Alert, Button, Card, Field, Input, PageHeader, SegmentedControl, Select,
  StatusText, StatStrip, Textarea,
} from './ui'

const EMPTY_PROFILE = {
  trades: ['PLUMBER'],
  primaryTrade: 'PLUMBER',
  area: '',
  bio: '',
  yearsExperience: 0,
  serviceRadiusKm: 20,
  shareDistance: true,
  availability: 'ONLINE',
  whatsappNumber: '',
  ratingVerified: false,
  verificationMinReviews: 5,
  verificationMinRating: 4.5,
  reviewCount: 0,
  averageRating: 0,
}

const orNull = (promise) =>
  promise.catch((err) => {
    if (err.status === 404) return null
    throw err
  })

/* The API always sends `trade` (primary) and `trades` (primary first). */
const profileFrom = (p) => ({
  trades: p.trades?.length ? p.trades : [p.trade],
  primaryTrade: p.trade,
  area: p.area,
  bio: p.bio ?? '',
  yearsExperience: p.yearsExperience ?? 0,
  serviceRadiusKm: p.serviceRadiusKm,
  shareDistance: p.shareDistance,
  availability: p.availability ?? 'ONLINE',
  whatsappNumber: p.whatsappNumber ?? '',
  ratingVerified: Boolean(p.ratingVerified),
  verificationMinReviews: p.verificationMinReviews ?? 5,
  verificationMinRating: p.verificationMinRating ?? 4.5,
  reviewCount: p.reviewCount ?? 0,
  averageRating: p.averageRating ?? 0,
})



function ShareToggle({ checked, onChange }) {
  return (
    <div className="space-y-1.5">
      <label className="flex min-h-12 cursor-pointer items-center justify-between gap-3 rounded-md border border-control bg-surface px-4 py-2">
        <span className="text-base text-ink">Show customers how far I am</span>
        <input
          type="checkbox"
          role="switch"
          checked={checked}
          onChange={(e) => onChange(e.target.checked)}
          className="size-6 shrink-0 accent-accent"
        />
      </label>
      <p className="text-sm text-ink-muted">
        {checked
          ? 'Customers see "About X km away" on your card.'
          : 'You still appear in search, but without a distance.'}
      </p>
    </div>
  )
}

export default function ProviderDashboard({ me, onLogout }) {
  const [tab, setTab] = useState('requests')
  /* Local copy of the signed-in user so a display-name save updates the
   * header and provider home at once. */
  const [user, setUser] = useState(me)
  const [profile, setProfile] = useState(EMPTY_PROFILE)
  const [reviewSummary, setReviewSummary] = useState(null)
  const [hasProfile, setHasProfile] = useState(false)
  const [bookings, setBookings] = useState([])
  const [conversations, setConversations] = useState([])
  const [openJobs, setOpenJobs] = useState([])
  const [notifications, setNotifications] = useState([])
  const [hasLocation, setHasLocation] = useState(false)
  const [quoteTemplates, setQuoteTemplates] = useState([])
  const [coords, setCoords] = useState(null)
  const [availability, setAvailability] = useState('ONLINE')
  const [removeLocation, setRemoveLocation] = useState(false)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [message, setMessage] = useState('')
  const [formError, setFormError] = useState('')
  const [listError, setListError] = useState('')
  const [requestsNotice, setRequestsNotice] = useState('')
  const [busyId, setBusyId] = useState(null)
  /* Browser alerts: off by default, persisted in localStorage. */
  const [browserAlerts, setBrowserAlerts] = useState(() => {
    try {
      return localStorage.getItem('fixr_browser_alerts') === 'true'
    } catch {
      return false
    }
  })
  const [notificationPermission, setNotificationPermission] = useState(() => {
    if (typeof Notification === 'undefined') return 'unsupported'
    return Notification.permission
  })
  /* Dedup set so an existing alert never re-fires across polls. */
  const notifiedIds = useRef(new Set(
    (() => { try { return JSON.parse(localStorage.getItem('fixr_notified_ids') ?? '[]') } catch { return [] } })()
  ))
  /* Inline release confirmation: { booking, reason } or null. */
  const [releaseDialog, setReleaseDialog] = useState(null)
  const [quoteTemplate, setQuoteTemplate] = useState({
    name: '',
    callOutFee: '',
    labor: '',
    parts: '',
    eta: '',
  })
  const { route, open: openChat, close: closeChat } = useChatRoute()
  const showSkeleton = useDelayedLoading(loading)

  /* Ratings live on the public provider profile, keyed by profile id. */
  const loadReviewSummary = useCallback((id) => {
    api(`/providers/${id}/reviews`)
      .then(setReviewSummary)
      .catch(() => null)
  }, [])

  /* Request browser notification permission when the provider enables alerts. */
  useEffect(() => {
    if (!browserAlerts || typeof Notification === 'undefined') return
    if (Notification.permission === 'default') {
      Notification.requestPermission().then(setNotificationPermission)
    }
  }, [browserAlerts])

  /* Short Web Audio chime — optional, muted by default in the sense that it
   * only sounds when browser alerts are enabled and permission is granted. */
  function playChime() {
    try {
      const AudioContext = window.AudioContext || window.webkitAudioContext
      if (!AudioContext) return
      const ctx = new AudioContext()
      const osc = ctx.createOscillator()
      const gain = ctx.createGain()
      osc.type = 'sine'
      osc.frequency.setValueAtTime(880, ctx.currentTime)
      osc.frequency.exponentialRampToValueAtTime(440, ctx.currentTime + 0.15)
      gain.gain.setValueAtTime(0.1, ctx.currentTime)
      gain.gain.exponentialRampToValueAtTime(0.01, ctx.currentTime + 0.15)
      osc.connect(gain)
      gain.connect(ctx.destination)
      osc.start()
      osc.stop(ctx.currentTime + 0.15)
      ctx.close()
    } catch {
      /* Chime is optional; silence is acceptable. */
    }
  }

  /* Fire a desktop notification (and chime) for a brand-new unread job alert. */
  const triggerBrowserAlert = useCallback((notification) => {
    if (!browserAlerts || typeof Notification === 'undefined') return
    if (notificationPermission !== 'granted') return
    if (notifiedIds.current.has(notification.id)) return
    notifiedIds.current.add(notification.id)
    try {
      localStorage.setItem('fixr_notified_ids', JSON.stringify([...notifiedIds.current]))
    } catch {
      /* localStorage dedup is best-effort. */
    }
    new Notification(notification.title, {
      body: notification.message,
      icon: '/favicon.ico',
    })
    playChime()
  }, [browserAlerts, notificationPermission])

  /* Open the inline release confirmation for a booking. */
  function openReleaseDialog(booking) {
    setReleaseDialog({ booking, reason: '' })
  }

  function cancelRelease() {
    setReleaseDialog(null)
  }

  /* Provider releases their own active booking (customer hasn't responded). */
  async function confirmRelease() {
    if (!releaseDialog) return
    const { booking, reason } = releaseDialog
    setBusyId(booking.id)
    try {
      const params = new URLSearchParams()
      if (reason && reason.trim()) params.set('reason', reason.trim())
      await api(`/bookings/${booking.id}/release?${params}`, { method: 'POST' })
      setReleaseDialog(null)
      setRequestsNotice('Job released. It has moved to Previous jobs.')
      await refreshRequests()
      await refreshNotifications()
    } catch (err) {
      setListError(
        err.status === 409
          ? 'This booking can no longer be released.'
          : err.status === 403
            ? err.message
            : "We couldn't release the job. Try again."
      )
    } finally {
      setBusyId(null)
    }
  }

  useEffect(() => {
    let cancelled = false
    Promise.all([
      orNull(api('/providers/me')),
      api('/bookings/incoming'),
      api('/conversations'),
      api('/jobs/open').catch(() => []),
      api('/notifications').catch(() => []),
    ])
      .then(([p, b, c, open, alerts]) => {
        if (cancelled) return
        if (p) {
          setProfile(profileFrom(p))
          setAvailability(p.availability ?? 'ONLINE')
          setHasLocation(p.hasLocation)
          setQuoteTemplates(p.quoteTemplates ?? [])
          loadReviewSummary(p.id)
        }
        setHasProfile(Boolean(p))
        setBookings(b)
        setConversations(c)
        setOpenJobs(open)
        setNotifications(alerts)
        setTab(p ? 'home' : 'profile')
      })
      .catch(() => {
        if (!cancelled) {
          setListError("We couldn't load your dashboard. Refresh the page to try again.")
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [loadReviewSummary])

  const refreshRequests = useCallback(
    () =>
      Promise.all([api('/bookings/incoming'), api('/conversations')])
        .then(([b, c]) => {
          setBookings(b)
          setConversations(c)
        })
        .catch(() => null),
    []
  )

  const refreshOpenJobs = useCallback(
    () => api('/jobs/open').then(setOpenJobs).catch(() => null),
    []
  )

  const refreshNotifications = useCallback(async () => {
    const tokenAtStart = getToken()
    const previousIds = new Set(notifications.map((n) => n.id))
    try {
      const data = await api('/notifications')
      /* Ignore a late response from a prior signed-in user. */
      if (getToken() === tokenAtStart) {
        setNotifications(data)
        window.dispatchEvent(new CustomEvent('fixr:notifications-updated', {
          detail: { items: data },
        }))
        /* Browser alerts for brand-new unread job notifications. */
        data.forEach((n) => {
          if (!n.read && !previousIds.has(n.id)) triggerBrowserAlert(n)
        })
      }
    } catch {
      return null
    }
    return null
  }, [notifications, triggerBrowserAlert])

  /* Bell read/clear actions publish their confirmed list; adopt it at once. */
  useEffect(() => {
    const onChanged = (event) => {
      const next = event.detail?.items
      if (Array.isArray(next) && getToken()) setNotifications(next)
    }
    window.addEventListener('fixr:notifications-changed', onChanged)
    return () => window.removeEventListener('fixr:notifications-changed', onChanged)
  }, [])

  const openNotifications = useCallback(() => {
    window.dispatchEvent(new CustomEvent('fixr:open-notifications'))
  }, [])

  const refreshProfile = useCallback(async () => {
    try {
      const p = await orNull(api('/providers/me'))
      if (p) {
        setProfile(profileFrom(p))
        setAvailability(p.availability ?? 'ONLINE')
        setHasLocation(p.hasLocation)
        setQuoteTemplates(p.quoteTemplates ?? [])
        loadReviewSummary(p.id)
      }
      setHasProfile(Boolean(p))
    } catch {
      /* Keep existing profile state if refresh fails. */
    }
  }, [loadReviewSummary])

  usePolling(refreshRequests, 30000, !route && tab === 'requests')
  usePolling(refreshOpenJobs, 30000, !route && tab === 'home')
  usePolling(refreshNotifications, 6000, !route && tab === 'home')
  usePolling(refreshProfile, 60000, !route && tab === 'profile' && hasProfile)

  function scrollToPreviousJobs() {
    requestAnimationFrame(() => requestAnimationFrame(() =>
      document.getElementById('previous-jobs')?.scrollIntoView({ block: 'start' })
    ))
  }

  useEffect(() => {
    const openPrevious = () => {
      if (route) closeChat()
      setTab('profile')
      scrollToPreviousJobs()
    }
    window.addEventListener('fixr:open-previous-jobs', openPrevious)
    return () => window.removeEventListener('fixr:open-previous-jobs', openPrevious)
  }, [route, closeChat])

  /* Active-request notifications land on Requests. */
  useEffect(() => {
    const openActive = () => {
      if (route) closeChat()
      setTab('requests')
    }
    window.addEventListener('fixr:open-active-jobs', openActive)
    return () => window.removeEventListener('fixr:open-active-jobs', openActive)
  }, [route, closeChat])

  const update = (e) => setProfile({ ...profile, [e.target.name]: e.target.value })

  /* The last trade cannot be removed: every provider needs at least one. */
  function toggleTrade(value) {
    setProfile((current) => {
      const checked = current.trades.includes(value)
      if (checked && current.trades.length === 1) return current
      const trades = checked
        ? current.trades.filter((t) => t !== value)
        : [...current.trades, value]
      const primaryTrade = trades.includes(current.primaryTrade)
        ? current.primaryTrade
        : trades[0]
      return { ...current, trades, primaryTrade }
    })
  }

  function changeTab(id) {
    if (route) closeChat()
    if (id !== 'requests') setRequestsNotice('')
    if (id === 'home') {
      refreshOpenJobs()
      refreshNotifications()
    }
    setTab(id)
  }

  function leaveChat() {
    closeChat()
    refreshRequests()
  }

  async function saveProfile(e) {
    e.preventDefault()
    if (saving) return
    setFormError('')
    setMessage('')
    setSaving(true)
    try {
      const saved = await api('/providers/me', {
        method: 'PUT',
        body: {
          trade: profile.primaryTrade,
          trades: profile.trades,
          primaryTrade: profile.primaryTrade,
          area: profile.area,
          bio: profile.bio,
          yearsExperience: Number(profile.yearsExperience),
          serviceRadiusKm: Number(profile.serviceRadiusKm),
          shareDistance: profile.shareDistance,
          availability: profile.availability,
          latitude: coords ? coords.latitude : null,
          longitude: coords ? coords.longitude : null,
          clearLocation: removeLocation,
          whatsappNumber: profile.whatsappNumber || null,
        },
      })
      setHasProfile(true)
      setHasLocation(saved.hasLocation)
      setCoords(null)
      setRemoveLocation(false)
      setMessage('Profile saved.')
    } catch (err) {
      const detail = typeof err.message === 'string' ? err.message : ''
      setFormError(
        err.status === 400
          ? detail.toLowerCase().includes('trade')
            ? detail
            : 'Check the form. Add your area and enter experience between 0 and 60 years.'
          : "We couldn't save your profile. Try again."
      )
    } finally {
      setSaving(false)
    }
  }

  async function respond(id, action) {
    if (busyId !== null) return
    setListError('')
    setBusyId(id)
    try {
      await api(`/bookings/${id}/${action}`, { method: 'PATCH' })
    } catch (err) {
      setListError(
        err.status === 409
          ? 'This request has already changed. The job may be booked.'
          : err.status === 403
            ? err.message
            : "We couldn't update the request. Try again."
      )
    }
    await refreshRequests()
    setBusyId(null)
  }

  function showPreviousJobs() {
    changeTab('profile')
    scrollToPreviousJobs()
  }

  function openJobClaimed(message) {
    setRequestsNotice(message)
    setTab('requests')
    refreshRequests()
  }

  function changeLocation(c) {
    setCoords(c)
    setRemoveLocation(c === null && hasLocation)
  }

  async function changeAvailability(status) {
    setAvailability(status)
    setProfile((current) => ({ ...current, availability: status }))
    try {
      await api(`/providers/me/availability?status=${status}`, { method: 'PATCH' })
    } catch {
      setListError("We couldn't update your availability.")
    }
  }

  async function saveQuoteTemplate(e) {
    e.preventDefault()
    try {
      await api('/providers/me/quote-templates', {
        method: 'PUT',
        body: [{
          name: quoteTemplate.name,
          callOutFee: Number(quoteTemplate.callOutFee),
          labor: Number(quoteTemplate.labor),
          parts: Number(quoteTemplate.parts),
          eta: quoteTemplate.eta,
        }],
      })
      setMessage('Quote template saved.')
      await refreshProfile()
    } catch {
      setFormError("We couldn't save the quote template.")
    }
  }

  async function uploadPortfolio(e) {
    const files = Array.from(e.target.files)
    if (files.length === 0) return
    const data = new FormData()
    files.forEach((file) => data.append('files', file))
    try {
      await api('/providers/me/portfolio', { method: 'POST', body: data })
      setMessage('Portfolio photos uploaded.')
      await refreshProfile()
    } catch {
      setFormError("We couldn't upload portfolio photos.")
    }
  }

  const activeRequests = bookings
    .filter((booking) =>
      ['PENDING', 'QUOTED', 'ACCEPTED'].includes(booking.status)
      && !['COMPLETED', 'CANCELLED', 'DISPUTED', 'CLOSED'].includes(booking.jobStatus)
    )
    .sort((a, b) => new Date(b.jobUpdatedAt ?? b.etaUpdatedAt ?? b.createdAt)
      - new Date(a.jobUpdatedAt ?? a.etaUpdatedAt ?? a.createdAt))
  const activeRequestJobIds = new Set(activeRequests.map((b) => b.jobId))
  const pending = activeRequests.filter((b) => b.status === 'PENDING').length
  const unreadMessages = conversations.reduce(
    (total, c) => total + (activeRequestJobIds.has(c.jobId) ? (c.unreadCount ?? 0) : 0),
    0
  )

  /* Snapshot of real activity: one booking per job, counted by job id. */
  const jobKey = (b) => b.jobId ?? b.id
  const completedJobs = new Set(
    bookings.filter((b) => b.jobStatus === 'COMPLETED').map(jobKey)
  ).size
  const activeJobs = new Set(
    bookings
      .filter(
        (b) =>
          b.status === 'ACCEPTED' &&
          !['COMPLETED', 'CANCELLED', 'DISPUTED'].includes(b.jobStatus)
      )
      .map(jobKey)
  ).size
  const quotedBookings = bookings.filter(
    (b) => b.status === 'ACCEPTED' || b.jobStatus === 'COMPLETED'
  )
  const hasQuoteValue = quotedBookings.some(
    (b) =>
      b.callOutFee != null ||
      b.labor != null ||
      b.parts != null ||
      b.agreedPrice != null
  )
  const quotedValue = quotedBookings.reduce(
    (sum, b) =>
      sum +
      Number(b.callOutFee ?? 0) +
      Number(b.labor ?? 0) +
      Number(b.parts ?? 0) +
      Number(b.agreedPrice ?? 0),
    0
  )
  const rating =
    reviewSummary && reviewSummary.count > 0 ? reviewSummary.average.toFixed(1) : '\u2014'
  const summary = summarizeProviderActions({
    bookings,
    openJobs,
    trades: hasProfile ? profile.trades : [],
    unreadMessages,
    unreadNotifications: notifications.filter((n) => !n.read).length,
  })
  const nav = [
    {
      id: 'home',
      label: 'Home',
      shortLabel: 'Home',
      Icon: House,
      actionCount: summary.homeActions,
    },
    {
      id: 'open',
      label: 'Open jobs',
      shortLabel: 'Open',
      Icon: Briefcase,
    },
    {
      id: 'requests',
      label: 'Requests',
      shortLabel: 'Requests',
      Icon: Inbox,
      count: pending,
      unreadCount: unreadMessages,
      actionCount: summary.requestActions,
    },
    { id: 'profile', label: 'Profile', shortLabel: 'Profile', Icon: User },
  ]
  const shownCoords = coords ?? (hasLocation && !removeLocation ? { saved: true } : null)
  const reviewTarget = Math.max(1, Number(profile.verificationMinReviews) || 5)
  const averageTarget = Number(profile.verificationMinRating) || 4.5
  const ratingProgress = Math.min(100, Math.round((profile.reviewCount / reviewTarget) * 100))
  const reviewsRemaining = Math.max(0, reviewTarget - profile.reviewCount)

  return (
    <AppShell
      me={user}
      onLogout={onLogout}
      nav={nav}
      active={tab}
      onChange={changeTab}
      hideMobileNav={Boolean(route)}
    >
      {showSkeleton ? (
        <LoadingRegion label="Loading your dashboard" className="space-y-4">
          <PageHeaderSkeleton />
          <SkeletonList label="Loading requests" count={2}>
            <JobCardSkeleton />
          </SkeletonList>
        </LoadingRegion>
      ) : loading ? null : route ? (
        <ChatView
          key={`${route.jobId}-${route.providerId}`}
          jobId={route.jobId}
          providerId={route.providerId}
          role="PROVIDER"
          onBack={leaveChat}
        />
      ) : (
        <div className="space-y-4">
          {tab === 'home' && (
            <>
              {availability === 'OFF_DUTY' && (
                <Card className="space-y-2 border-line bg-surface-soft">
                  <p className="text-sm text-ink-muted">
                    You're off-duty — switch to Online to receive new job alerts.
                  </p>
                </Card>
              )}
              <ProviderHome
              me={user}
              profile={profile}
              hasProfile={hasProfile}
              availability={availability}
              onAvailabilityChange={changeAvailability}
              bookings={bookings}
              conversations={conversations}
              openJobs={openJobs}
              notifications={notifications}
              metrics={{ activeJobs, completedJobs, quotedValue, hasQuoteValue, rating }}
              onNavigate={changeTab}
              onOpenNotifications={openNotifications}
            />
            </>
          )}
          {tab === 'open' && (
            <>
              {availability === 'OFF_DUTY' && (
                <Card className="space-y-2 border-line bg-surface-soft">
                  <p className="text-sm text-ink-muted">
                    You're off-duty — switch to Online to receive new job alerts.
                  </p>
                </Card>
              )}
              <OpenJobs
                profileTrades={hasProfile ? profile.trades : []}
                quoteTemplates={quoteTemplates}
                onClaimed={openJobClaimed}
              />
            </>
          )}
          {tab === 'profile' && (
            <section className="space-y-4">
              <PageHeader
                eyebrow="Your business"
                title="Your profile"
                description="Trades, service area and the details customers see."
              />

              {hasProfile && (
                <Card className="space-y-3">
                  <DisplayNameEditor me={user} onSaved={(updated) => { setUser(updated); refreshRequests() }} />
                </Card>
              )}
              {hasProfile && (
                <Card className="space-y-3">
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div className="min-w-0 space-y-1">
                      <h2 className="text-base font-semibold">Verified Pro</h2>
                      {profile.ratingVerified ? (
                        <p className="text-sm text-ink-muted">
                          Verified Pro active · Keep a {averageTarget.toFixed(1)}★+ average to stay verified.
                        </p>
                      ) : profile.reviewCount >= reviewTarget ? (
                        <p className="text-sm text-ink-muted">
                          {profile.averageRating.toFixed(1)}★ average · Reach {averageTarget.toFixed(1)}★ to earn Verified Pro.
                        </p>
                      ) : (
                        <p className="text-sm text-ink-muted">
                          {profile.reviewCount} of {reviewTarget} rated jobs · {profile.averageRating > 0 ? `${profile.averageRating.toFixed(1)}★` : 'No ratings yet'}
                          {reviewsRemaining > 0 ? ` — ${reviewsRemaining} more rated ${reviewsRemaining === 1 ? 'job' : 'jobs'} to earn Verified Pro` : ''}
                        </p>
                      )}
                    </div>
                    {profile.ratingVerified && <VerifiedProBadge provider={profile} compact />}
                  </div>
                  <div
                    role="progressbar"
                    aria-label="Progress toward Verified Pro"
                    aria-valuemin={0}
                    aria-valuemax={reviewTarget}
                    aria-valuenow={Math.min(profile.reviewCount, reviewTarget)}
                    className="h-2 overflow-hidden rounded-full bg-surface-soft"
                  >
                    <span
                      className="block h-full rounded-full bg-accent transition-[width] duration-300"
                      style={{ width: `${ratingProgress}%` }}
                    />
                  </div>
                  <p className="text-xs text-ink-muted">
                    Requires {reviewTarget} rated jobs and a {averageTarget.toFixed(1)}★ average. Earned through customer ratings only — not an ID or background check.
                  </p>
                </Card>
              )}
              {hasProfile && (
                <Card className="space-y-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="min-w-0">
                      <p className="text-sm font-semibold">Availability</p>
                      <p className="text-sm text-ink-muted">
                        Customers see this on your profile right away.
                      </p>
                    </div>
                    <SegmentedControl
                      className="w-full sm:w-auto sm:min-w-[300px]"
                      label="Availability"
                      value={availability}
                      onChange={changeAvailability}
                      options={[
                        { value: 'ONLINE', label: 'Online' },
                        { value: 'BUSY', label: 'Busy' },
                        { value: 'OFF_DUTY', label: 'Off-duty' },
                      ]}
                    />
                  </div>
                </Card>
              )}

              {hasProfile && (
                <Card className="space-y-3">
                  <div className="flex min-w-0 flex-wrap items-center justify-between gap-3">
                    <div className="min-w-0 space-y-1">
                      <p className="text-sm font-semibold">Browser alerts</p>
                      <p className="text-sm text-ink-muted">
                        Get a desktop notification (with optional chime) when a new
                        job alert arrives while you're on Fixr.
                      </p>
                    </div>
                    <label className="flex cursor-pointer items-center gap-3 rounded-md border border-control bg-surface px-4 py-2">
                      <input
                        type="checkbox"
                        role="switch"
                        checked={browserAlerts}
                        onChange={(e) => {
                          setBrowserAlerts(e.target.checked)
                          try {
                            localStorage.setItem(
                              'fixr_browser_alerts',
                              String(e.target.checked)
                            )
                          } catch {
                            /* localStorage is best-effort. */
                          }
                        }}
                        className="size-6 shrink-0 accent-accent"
                        disabled={typeof Notification === 'undefined'}
                      />
                      <span className="text-sm text-ink">
                        {browserAlerts ? 'On' : 'Off'}
                      </span>
                      {notificationPermission === 'granted' && (
                        <span className="text-xs text-ink-muted">Permission granted</span>
                      )}
                      {notificationPermission === 'denied' && (
                        <span className="text-xs text-ink-muted">
                          Permission denied — enable in browser settings
                        </span>
                      )}
                    </label>
                  </div>
                </Card>
              )}

              {hasProfile && (
                <Card className="space-y-3">
                  <Verification me={user} />
                </Card>
              )}

              {!hasProfile && (
                <Alert tone="info">Finish your profile so customers can find and book you.</Alert>
              )}

              <div className="space-y-4 lg:grid lg:grid-cols-2 lg:items-start lg:gap-6 lg:space-y-0">
                {/* Section 1: Services & area */}
                <Card className="space-y-4">
                  <form onSubmit={saveProfile} className="space-y-4">
                    <fieldset className="space-y-2">
                      <legend className="text-sm font-medium text-ink">My trades</legend>
                      <p className="text-sm text-ink-muted">
                        Pick every trade you work in. Customers can find you under each one.
                      </p>
                      <div className="grid gap-2 sm:grid-cols-2">
                        {TRADES.map((t) => {
                          const checked = profile.trades.includes(t.value)
                          const lastOne = checked && profile.trades.length === 1
                          const { Icon } = tradeMeta(t.value)
                          return (
                            <div
                              key={t.value}
                              className={`trade-card trade-${t.value.toLowerCase()} flex min-h-12 items-center justify-between gap-2 rounded-md border px-3 ${
                                checked ? 'border-accent bg-accent-soft' : 'border-control bg-surface'
                              }`}
                            >
                              <label className="flex min-h-12 min-w-0 flex-1 cursor-pointer items-center gap-3">
                                <input
                                  type="checkbox"
                                  className="size-5 shrink-0 accent-accent"
                                  checked={checked}
                                  disabled={lastOne}
                                  onChange={() => toggleTrade(t.value)}
                                  aria-describedby={lastOne ? 'trades-minimum' : undefined}
                                />
                                <span className={`trade-icon-badge trade-${t.value.toLowerCase()} size-7 shrink-0 ${checked ? 'bg-accent-soft text-accent' : 'bg-surface-soft text-ink-muted'}`}>
                                  <Icon className="trade-icon size-4" aria-hidden="true" />
                                </span>
                                <span className="flex-1 min-w-0 truncate text-base">{t.label}</span>
                              </label>
                              {checked && (
                                <label className="flex min-h-12 shrink-0 cursor-pointer items-center gap-2 text-sm">
                                  <input
                                    type="radio"
                                    name="primaryTrade"
                                    className="size-5 accent-accent"
                                    checked={profile.primaryTrade === t.value}
                                    onChange={() =>
                                      setProfile((current) => ({ ...current, primaryTrade: t.value }))
                                    }
                                  />
                                  Primary
                                </label>
                              )}
                            </div>
                          )
                        })}
                      </div>
                      <p id="trades-minimum" className="text-sm text-ink-muted">
                        Keep at least one trade selected. Your primary trade is the one shown on
                        your card.
                      </p>
                    </fieldset>
                    <Field label="Suburb or area you cover">
                      <Input
                        name="area"
                        value={profile.area}
                        onChange={update}
                        placeholder="e.g. Midrand, Gauteng"
                        required
                      />
                    </Field>

                    <Field label="Service radius">
                      <Select
                        name="serviceRadiusKm"
                        value={profile.serviceRadiusKm}
                        onChange={update}
                      >
                        {[...new Set([...RADII, Number(profile.serviceRadiusKm)])]
                          .sort((a, b) => a - b)
                          .map((km) => (
                            <option key={km} value={km}>Up to {km} km</option>
                          ))}
                      </Select>
                    </Field>

                    <LocationControl
                      purpose="Optional. Share a spot about 1 km wide, so Fixr can match you with jobs near you. Customers never see it. They only see a distance, if you allow it below."
                      coords={shownCoords}
                      onChange={changeLocation}
                      doneText={
                        coords ? 'New location ready. Save to keep it.' : 'Location saved (about 1 km accuracy)'
                      }
                    />

                    <ShareToggle
                      checked={profile.shareDistance}
                      onChange={(shareDistance) => setProfile({ ...profile, shareDistance })}
                    />

                    <Field label="WhatsApp number">
                      <Input
                        name="whatsappNumber"
                        value={profile.whatsappNumber}
                        onChange={update}
                        placeholder="e.g. 082 123 4567"
                        maxLength={20}
                      />
                      <p className="text-sm text-ink-muted">
                        Shared with customers only after they send a request or book you, so you can
                        discuss details and payment on WhatsApp.
                      </p>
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

                    <Button type="submit" className="w-full" aria-busy={saving}>
                      {saving ? 'Saving...' : 'Save profile'}
                    </Button>
                  </form>
                </Card>

                {/* Section 2: Pricing & showcase */}
                <Card className="space-y-4">
                  <p className="font-semibold">Quote template</p>
                  <form onSubmit={saveQuoteTemplate} className="space-y-3">
                    <Field label="Name">
                      <Input
                        value={quoteTemplate.name}
                        onChange={(e) => setQuoteTemplate({ ...quoteTemplate, name: e.target.value })}
                        required
                      />
                    </Field>
                    <Field label="Call-out fee">
                      <Input
                        type="number"
                        min="0"
                        value={quoteTemplate.callOutFee}
                        onChange={(e) => setQuoteTemplate({ ...quoteTemplate, callOutFee: e.target.value })}
                        required
                      />
                    </Field>
                    <Field label="Labor">
                      <Input
                        type="number"
                        min="0"
                        value={quoteTemplate.labor}
                        onChange={(e) => setQuoteTemplate({ ...quoteTemplate, labor: e.target.value })}
                        required
                      />
                    </Field>
                    <Field label="Parts">
                      <Input
                        type="number"
                        min="0"
                        value={quoteTemplate.parts}
                        onChange={(e) => setQuoteTemplate({ ...quoteTemplate, parts: e.target.value })}
                        required
                      />
                    </Field>
                    <Field label="ETA">
                      <Input
                        value={quoteTemplate.eta}
                        onChange={(e) => setQuoteTemplate({ ...quoteTemplate, eta: e.target.value })}
                        required
                      />
                    </Field>
                    <Button type="submit" className="w-full">Save template</Button>
                  </form>
                  <Field label="Portfolio photos">
                    <Input
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      multiple
                      onChange={uploadPortfolio}
                    />
                  </Field>
                </Card>
              </div>

              <section id="previous-jobs" aria-labelledby="provider-previous-title" className="min-w-0 space-y-3 scroll-mt-20">
                <div>
                  <h2 id="provider-previous-title" className="text-lg font-semibold">Previous jobs</h2>
                  <p className="text-sm text-ink-muted">Completed and closed requests.</p>
                </div>
                <ProviderPreviousJobs bookings={bookings} onOpenChat={openChat} />
              </section>
            </section>
          )}

          {tab === 'requests' && (
            <>
              <section className="space-y-4">
              <PageHeader
                eyebrow="Your work"
                title="Booking requests"
                description="Accept or decline, send quotes, update the job and finish with the customer PIN."
              />

              <section aria-labelledby="requests-stats-title">
                <StatStrip
                  items={[
                    { label: 'Completed', value: completedJobs },
                    { label: 'Active', value: activeJobs },
                    {
                      label: 'Quoted value',
                      value: hasQuoteValue ? formatCurrency(quotedValue) : '\u2014',
                    },
                    { label: 'Avg rating', value: rating },
                  ]}
                />
              </section>

              {requestsNotice && <Alert tone="success">{requestsNotice}</Alert>}

              {listError && <Alert>{listError}</Alert>}

              {activeRequests.length === 0 && (
                <Card className="space-y-3 text-center">
                  <h3 className="text-base font-semibold">No active requests</h3>
                  <p className="text-sm text-ink-muted">New bookings appear here. Find finished and closed work in Profile.</p>
                  <Button variant="secondary" onClick={showPreviousJobs}>Previous jobs in Profile</Button>
                </Card>
              )}

              <ul className="space-y-3 lg:grid lg:grid-cols-2 lg:items-start lg:gap-4 lg:space-y-0">
                {activeRequests.map((b) => {
                  const [label, detail] =
                    b.status === 'ACCEPTED' && b.jobStatus === 'COMPLETED'
                      ? ['Completed', '']
                      : b.status === 'ACCEPTED'
                        ? ['Accepted', '']
                        : BOOKING_STATUS[b.status] ?? [b.status, '']
                  const unread = conversations.find((c) => c.jobId === b.jobId)?.unreadCount ?? 0
                  const action = bookingAction(b)
                  return (
                    <li key={b.id}>
                      <Card className="space-y-3">
                        <div className="space-y-1">
                          <div className="flex flex-wrap items-start justify-between gap-2">
                            <h3 className="min-w-0 flex-1 text-base font-semibold">
                              {sentenceCase(b.jobTitle)}
                            </h3>
                            {action && <ActionDot />}
                          </div>
                          <StatusText label={label} detail={detail} />
                          <p className="text-sm text-ink-muted">
                            {titleCase(b.jobArea)} &middot; {b.customerName} &middot;{' '}
                            {formatDate(b.createdAt)}
                          </p>
                          {typeof b.distanceKm === 'number' && (
                            <p className="text-sm text-ink-muted">{distanceText(b.distanceKm)}</p>
                          )}
                        </div>

                        <p className="text-sm leading-6">{b.jobDescription}</p>
                        {b.message && (
                          <p className="text-sm italic text-ink-muted">
                            &ldquo;{b.message}&rdquo;
                          </p>
                        )}

                        {b.jobStreetAddress && (
                          <p className="text-sm">
                            <span className="font-semibold">Address:</span> {b.jobStreetAddress}
                          </p>
                        )}
                        {b.jobAddressHidden && (
                          <p className="text-sm text-ink-muted">
                            Exact address is shared after you accept.
                          </p>
                        )}

                        {b.jobPhotoUrls?.length > 0 && (
                          <div className="grid grid-cols-4 gap-2">
                            {b.jobPhotoUrls.map((url) => (
                              <a key={url} href={apiUrl(url)} target="_blank" rel="noreferrer">
                                <img
                                  src={apiUrl(url)}
                                  alt="Photo of the problem"
                                  loading="lazy"
                                  className="aspect-square w-full rounded-md border border-line object-cover"
                                />
                              </a>
                            ))}
                          </div>
                        )}

                        <AgreedPriceEditor booking={b} onChanged={refreshRequests} />

                        {b.completionPhotoUrls?.length > 0 && (
                          <div className="space-y-1">
                            <p className="text-sm font-semibold">Completion photos</p>
                            <div className="grid grid-cols-4 gap-2">
                              {b.completionPhotoUrls.map((url) => (
                                <a key={url} href={apiUrl(url)} target="_blank" rel="noreferrer">
                                  <img
                                    src={apiUrl(url)}
                                    alt="Photo of the finished work"
                                    loading="lazy"
                                    className="aspect-square w-full rounded-md border border-line object-cover"
                                  />
                                </a>
                              ))}
                            </div>
                          </div>
                        )}

                        {b.status === 'ACCEPTED' && b.jobStatus !== 'COMPLETED' && (
                          <JobPhotoSection
                            jobId={b.jobId}
                            canUpload="COMPLETION"
                            onChanged={refreshRequests}
                          />
                        )}

                        {b.status === 'PENDING' && (
                          <div className="grid grid-cols-2 gap-3">
                            <Button
                              aria-busy={busyId === b.id}
                              onClick={() => respond(b.id, 'accept')}
                            >
                              Accept
                            </Button>
                            <Button
                              variant="danger"
                              aria-busy={busyId === b.id}
                              onClick={() => respond(b.id, 'decline')}
                            >
                              Decline
                            </Button>
                          </div>
                        )}

                        {/* Release job: calm outline action, clearly separate from teal Finish job.
                         * Shown when the customer hasn't agreed to a price yet. */}
                        {(['PENDING', 'QUOTED', 'ACCEPTED'].includes(b.status)
                          && !['COMPLETED', 'CANCELLED', 'DISPUTED'].includes(b.jobStatus)
                          && b.agreedPriceStatus !== 'APPROVED') && (
                          <Button
                            variant="outline"
                            className="w-full"
                            aria-busy={busyId === b.id}
                            disabled={busyId !== null && busyId !== b.id}
                            onClick={() => openReleaseDialog(b)}
                          >
                            Release job
                          </Button>
                        )}

                        <ProviderBookingActions
                          booking={b}
                          quoteTemplates={quoteTemplates}
                          onChanged={refreshRequests}
                        />

                        {b.status === 'ACCEPTED' && b.jobStatus !== 'COMPLETED' && b.jobStreetAddress && (
                          <a
                            href={directionsUrl(b.jobStreetAddress, b.jobArea)}
                            target="_blank"
                            rel="noreferrer"
                            className="inline-flex min-h-12 w-full items-center justify-center rounded-md border border-accent bg-surface px-5 text-base font-medium text-accent transition-colors duration-150 hover:bg-accent-soft"
                          >
                            Get directions
                          </a>
                        )}

                        {b.status !== 'DECLINED' && (
                          <div className="space-y-2">
                            <Button
                              variant="secondary"
                              className="w-full"
                              onClick={() => openChat(b.jobId, b.providerId)}
                            >
                              Message {b.customerName}
                              {unread > 0 ? ` (${unread} new)` : ''}
                            </Button>
                            {!profile.whatsappNumber.trim() && (
                              <p className="text-sm leading-5 text-ink-muted">
                                Add your WhatsApp number in Profile so customers can message you after they request or book you.
                              </p>
                            )}
                            {b.jobStatus !== 'COMPLETED' && (
                              <p className="text-sm leading-5 text-ink-muted">
                                Discuss details and payment in chat or WhatsApp. Ask the customer for their Completion PIN once the work is done, then enter it via Finish job.
                              </p>
                            )}
                          </div>
                        )}
                      </Card>
                    </li>
                  )
                })}
              </ul>
            </section>

            {releaseDialog && (
              <Card className="space-y-3 rounded-md border-line bg-surface">
                <h3 className="text-base font-semibold">Release this job?</h3>
                <p className="text-sm text-ink-muted">
                  It will move to Previous jobs. The customer will be notified that
                  you released it, and the job will open again for other pros.
                </p>
                <Field label="Reason (optional)">
                  <Textarea
                    value={releaseDialog.reason}
                    onChange={(e) =>
                      setReleaseDialog({ ...releaseDialog, reason: e.target.value })
                    }
                    placeholder="Customer did not respond"
                    maxLength={300}
                    rows={2}
                  />
                </Field>
                {listError && <Alert>{listError}</Alert>}
                <div className="grid gap-2 sm:grid-cols-2">
                  <Button
                    variant="outline"
                    onClick={cancelRelease}
                  >
                    Keep job
                  </Button>
                  <Button
                    aria-busy={busyId === releaseDialog.booking.id}
                    disabled={busyId !== null && busyId !== releaseDialog.booking.id}
                    onClick={confirmRelease}
                  >
                    Confirm release
                  </Button>
                </div>
              </Card>
            )}
            </>
          )}
        </div>
      )}
    </AppShell>
  )
}
