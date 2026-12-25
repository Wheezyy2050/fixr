import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { ClipboardList, Heart, House, Plus, Search, User } from 'lucide-react'
import { api, getToken } from './api'
import AppShell from './AppShell'
import ChatView from './ChatView'
import { EMPTY_JOB } from './constants'
import CustomerHome from './CustomerHome'
import DisplayNameEditor from './DisplayNameEditor'
import Favorites from './Favorites'
import FindProviders from './FindProviders'
import { useChatRoute, useDelayedLoading, usePolling } from './hooks'
import JobCard from './JobCard'
import PostJob from './PostJob'
import ProviderDetail from './ProviderDetail'
import RateJobPrompt from './RateJobPrompt'
import { CustomerPreviousJobs } from './PreviousJobs'
import { JobCardSkeleton, SkeletonList } from './Skeletons'
import { Alert, Button, Card, PageHeader } from './ui'

const NAV = [
  { id: 'home', label: 'Home', shortLabel: 'Home', Icon: House },
  { id: 'post', label: 'Post a job', shortLabel: 'Post', Icon: Plus },
  { id: 'find', label: 'Find', shortLabel: 'Find', Icon: Search },
  { id: 'jobs', label: 'My jobs', shortLabel: 'Jobs', Icon: ClipboardList },
  { id: 'saved', label: 'Saved', shortLabel: 'Saved', Icon: Heart },
  { id: 'account', label: 'Profile', shortLabel: 'Profile', Icon: User },
]

/* Phones get five flat tabs; Post stays reachable from Home and the sidebar. */
const MOBILE_NAV_IDS = ['home', 'find', 'jobs', 'saved', 'account']

const ACTIVE_JOB_STATUSES = ['OPEN', 'QUOTED', 'BOOKED', 'ON_THE_WAY', 'IN_PROGRESS']

const fetchAll = () =>
  Promise.all([
    api('/jobs/mine'),
    api('/bookings/mine'),
    api('/conversations'),
    api('/notifications').catch(() => []),
  ])

export default function CustomerDashboard({ me, onLogout }) {
  const [tab, setTab] = useState('home')
  /* Local copy of the signed-in user so a display-name save updates the
   * header and customer home at once. */
  const [user, setUser] = useState(me)
  const [viewingProviderId, setViewingProviderId] = useState(null)
  const [savedVersion, setSavedVersion] = useState(0)
  const [findTrade, setFindTrade] = useState('')
  const [jobs, setJobs] = useState([])
  const [bookings, setBookings] = useState([])
  const [conversations, setConversations] = useState([])
  const [notifications, setNotifications] = useState([])
  const [focusedJobId, setFocusedJobId] = useState(null)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState('')
  const [notice, setNotice] = useState(null)
  const [selectedRatingBooking, setSelectedRatingBooking] = useState(null)
  const [dismissedRatings, setDismissedRatings] = useState([])
  const [form, setForm] = useState(EMPTY_JOB)
  const [files, setFiles] = useState([])
  const { route, open: openChat, close: closeChat } = useChatRoute()
  const listScroll = useRef(0)
  /* Latest-fetch sequence: a poll resolving after a newer one (or after a
   * bell clear/read) must not overwrite fresher jobs or notification state. */
  const fetchSeq = useRef(0)
  const showSkeleton = useDelayedLoading(loading)
  /* Only conversations on jobs still shown inside My jobs count toward the
   * unread-messages banner and the My jobs badge. Threads on COMPLETED /
   * cancelled / released jobs live in Previous jobs (Profile) and must not
   * inflate a badge on an empty active-jobs screen. */
  const activeJobStatuses = useMemo(() => new Set(ACTIVE_JOB_STATUSES), [])
  const unreadMessages = useMemo(() => conversations
    .filter((c) => activeJobStatuses.has(c.jobStatus))
    .reduce((total, c) => total + (c.unreadCount ?? 0), 0), [conversations, activeJobStatuses])
  const unreadNotifications = notifications.filter((n) => !n.read).length
  const activeJobs = useMemo(() => jobs
    .filter((job) => ACTIVE_JOB_STATUSES.includes(job.status))
    .sort((a, b) => {
      const aUpdated = a.statusHistory?.at(-1)?.changedAt ?? a.createdAt
      const bUpdated = b.statusHistory?.at(-1)?.changedAt ?? b.createdAt
      return new Date(bUpdated) - new Date(aUpdated)
    }), [jobs])
  const pendingRatings = useMemo(() => bookings
    .filter((booking) => booking.jobStatus === 'COMPLETED'
      && booking.status === 'ACCEPTED'
      && !booking.reviewed)
    .sort((a, b) => new Date(b.jobUpdatedAt ?? b.createdAt) - new Date(a.jobUpdatedAt ?? a.createdAt)), [bookings])
  const ratingBooking = selectedRatingBooking
    ?? pendingRatings.find((booking) => !dismissedRatings.includes(booking.id))
    ?? null
  /* Sidebar badge counts only the active jobs shown in My jobs. */
  const nav = NAV.map((item) =>
    item.id === 'jobs'
      ? { ...item, count: activeJobs.length, unreadCount: unreadMessages }
      : item
  )
  const mobileNav = nav.filter((item) => MOBILE_NAV_IDS.includes(item.id))

  const apply = useCallback(([j, b, c, n]) => {
    setJobs(j)
    setBookings(b)
    setConversations(c)
    setNotifications(n ?? [])
    /* Publish with the same render tick, so the bell badge and the
     * CustomerHome summary row move together with the job cards. */
    window.dispatchEvent(new CustomEvent('fixr:notifications-updated', {
      detail: { items: n ?? [] },
    }))
  }, [])

  const openNotifications = useCallback(() => {
    window.dispatchEvent(new CustomEvent('fixr:open-notifications'))
  }, [])

  const refresh = useCallback(() => {
    const tokenAtStart = getToken()
    const seq = ++fetchSeq.current
    return fetchAll()
      .then((data) => {
        if (seq !== fetchSeq.current || getToken() !== tokenAtStart) return null
        apply(data)
        return null
      })
      .catch(() => null)
  }, [apply])

  /* Bell read/clear actions publish their confirmed list; adopt it at once
   * (updating CustomerHome's unread row) and invalidate in-flight polls. */
  useEffect(() => {
    const onChanged = (event) => {
      const next = event.detail?.items
      if (!Array.isArray(next) || !getToken()) return
      fetchSeq.current += 1
      setNotifications(next)
    }
    window.addEventListener('fixr:notifications-changed', onChanged)
    return () => window.removeEventListener('fixr:notifications-changed', onChanged)
  }, [])

  /* Opening a conversation marks its incoming messages as read. Refresh at
   * once so the CustomerHome banner and the My jobs badge stay in step with
   * the just-read thread instead of waiting for the next poll. */
  useEffect(() => {
    const onMessagesRead = () => {
      if (!getToken()) return
      fetchSeq.current += 1
      refresh()
    }
    window.addEventListener('fixr:messages-read', onMessagesRead)
    return () => window.removeEventListener('fixr:messages-read', onMessagesRead)
  }, [refresh])

  function scrollToPreviousJobs() {
    requestAnimationFrame(() => requestAnimationFrame(() =>
      document.getElementById('previous-jobs')?.scrollIntoView({ block: 'start' })
    ))
  }

  useEffect(() => {
    let cancelled = false
    const tokenAtStart = getToken()
    const seq = ++fetchSeq.current
    const isStale = () => cancelled || seq !== fetchSeq.current || getToken() !== tokenAtStart
    fetchAll()
      .then((data) => {
        if (isStale()) return
        apply(data)
        setLoadError('')
      })
      .catch(() => {
        if (!isStale()) setLoadError("We couldn't load your jobs. Refresh the page to try again.")
      })
      .finally(() => {
        if (!isStale()) setLoading(false)
      })
    return () => {
      cancelled = true
      fetchSeq.current += 1
    }
  }, [apply])

  usePolling(refresh, 6000, !route && tab !== 'post')

  useEffect(() => {
    const openPrevious = (event) => {
      if (route) closeChat()
      setViewingProviderId(null)
      setFocusedJobId(event.detail?.jobId ?? null)
      setTab('account')
      scrollToPreviousJobs()
    }
    window.addEventListener('fixr:open-previous-jobs', openPrevious)
    return () => window.removeEventListener('fixr:open-previous-jobs', openPrevious)
  }, [route, closeChat])

  /* Active-job notifications land on My jobs, on that job. */
  useEffect(() => {
    const openActive = (event) => {
      if (route) closeChat()
      setViewingProviderId(null)
      setFocusedJobId(event.detail?.jobId ?? null)
      setTab('jobs')
    }
    window.addEventListener('fixr:open-active-jobs', openActive)
    return () => window.removeEventListener('fixr:open-active-jobs', openActive)
  }, [route, closeChat])

  function openRating(booking) {
    setSelectedRatingBooking(booking)
  }

  function dismissRating() {
    if (ratingBooking) setDismissedRatings((current) => [...current, ratingBooking.id])
    setSelectedRatingBooking(null)
  }

  function finishRating(bookingId) {
    setSelectedRatingBooking(null)
    setDismissedRatings((current) => [...current, bookingId])
    refresh()
  }

  function showPreviousJobs() {
    changeTab('account')
    scrollToPreviousJobs()
  }

  function changeTab(id) {
    setNotice(null)
    if (route) closeChat()
    setViewingProviderId(null)
    setTab(id)
  }

  function openProvider(id) {
    listScroll.current = window.scrollY
    setViewingProviderId(id)
  }

  function closeProvider() {
    setViewingProviderId(null)
    setSavedVersion((v) => v + 1)
    requestAnimationFrame(() => window.scrollTo(0, listScroll.current))
  }

  function leaveChat() {
    closeChat()
    refresh()
  }

  function startPost(trade) {
    setForm((f) => ({ ...f, trade }))
    changeTab('post')
  }

  function browseTrade(trade) {
    setFindTrade(trade)
    changeTab('find')
  }

  /* Starts a fresh job with the old trade and area, but nothing auto-submitted. */
  function bookAgain({ trade, area }) {
    setForm({ ...EMPTY_JOB, trade: trade ?? '', area: area ?? '' })
    setFiles([])
    changeTab('post')
  }

  async function handlePosted(photoProblem) {
    setForm(EMPTY_JOB)
    setFiles([])
    await refresh()
    setNotice(
      photoProblem
        ? { tone: 'error', text: "Your job is posted, but the photos didn't upload." }
        : { tone: 'success', text: 'Your job is posted.' }
    )
    setTab('jobs')
  }

  return (
    <AppShell
      me={user}
      onLogout={onLogout}
      nav={nav}
      mobileNav={mobileNav}
      active={tab}
      onChange={changeTab}
      hideMobileNav={Boolean(route)}
    >
      <div className="space-y-4">
        {loadError && <Alert>{loadError}</Alert>}

        {route ? (
          <ChatView
            key={`${route.jobId}-${route.providerId}`}
            jobId={route.jobId}
            providerId={route.providerId}
            role="CUSTOMER"
            onBack={leaveChat}
          />
        ) : (
          <>
            {/* Kept mounted while a profile is open, so search filters survive Back. */}
            <div className={viewingProviderId ? 'hidden' : ''}>
              {tab === 'home' && (
                <CustomerHome
                  me={user}
                  jobs={activeJobs}
                  bookings={bookings}
                  pendingRatings={pendingRatings}
                  unreadNotifications={unreadNotifications}
                  unreadMessages={unreadMessages}
                  onOpenNotifications={openNotifications}
                  onRateJob={openRating}
                  loading={loading}
                  onNavigate={changeTab}
                  onPostTrade={startPost}
                  onBrowseTrade={browseTrade}
                  onOpenProvider={openProvider}
                />
              )}

              {tab === 'jobs' && (
                <section className="space-y-4">
                  <PageHeader
                    eyebrow="Your work"
                    title="My jobs"
                    description="Your current jobs, with their quotes, PINs and receipts."
                  />
                  {notice && <Alert tone={notice.tone}>{notice.text}</Alert>}
                  {pendingRatings[0] && (
                    <div className="flex min-w-0 flex-wrap items-center justify-between gap-3 rounded-md border border-accent/30 bg-surface p-4">
                      <p className="min-w-0 break-words text-sm">
                        Rate {pendingRatings[0].providerName || 'your pro'} when you have a moment.
                      </p>
                      <Button className="shrink-0" onClick={() => openRating(pendingRatings[0])}>
                        Rate now
                      </Button>
                    </div>
                  )}

                  {showSkeleton ? (
                    <SkeletonList label="Loading your jobs">
                      <JobCardSkeleton />
                    </SkeletonList>
                  ) : loading ? null : activeJobs.length === 0 ? (
                    <Card className="space-y-4 text-center">
                      <h3 className="text-base font-semibold">No active jobs</h3>
                      <p className="text-sm text-ink-muted">
                        Post a job to find a local pro, or check your previous jobs in Profile.
                      </p>
                      <div className="flex flex-wrap justify-center gap-2">
                        <Button onClick={() => changeTab('post')}>Post a job</Button>
                        <Button variant="secondary" onClick={showPreviousJobs}>Previous jobs in Profile</Button>
                      </div>
                    </Card>
                  ) : (
                    <ul className="space-y-3">
                      {activeJobs.map((job) => (
                        <JobCard
                          key={job.id}
                          job={job}
                          requests={bookings.filter((b) => b.jobId === job.id)}
                          conversations={conversations.filter((c) => c.jobId === job.id)}
                          onOpenChat={openChat}
                          onOpenProvider={openProvider}
                          onBookAgain={bookAgain}
                          onRateJob={openRating}
                          onChanged={refresh}
                          highlighted={focusedJobId === job.id}
                        />
                      ))}
                    </ul>
                  )}
                </section>
              )}

              {tab === 'find' && (
                <FindProviders
                  jobs={jobs}
                  initialTrade={findTrade}
                  onPostJob={startPost}
                  onOpenProvider={openProvider}
                />
              )}

              {tab === 'saved' && (
                <Favorites
                  key={savedVersion}
                  onOpenProvider={openProvider}
                  onBookAgain={bookAgain}
                  onFind={() => changeTab('find')}
                />
              )}

              {tab === 'account' && (
                <section className="space-y-4">
                  <PageHeader
                    eyebrow="Account"
                    title="Your profile"
                    description="Your display name shows on job cards, requests, saved pros and receipts."
                  />
                  <Card className="space-y-3">
                    <DisplayNameEditor
                      me={user}
                      onSaved={(updated) => { setUser(updated); refresh() }}
                    />
                  </Card>
                  <section id="previous-jobs" aria-labelledby="customer-previous-title" className="min-w-0 space-y-3 scroll-mt-20">
                    <div>
                      <h2 id="customer-previous-title" className="text-lg font-semibold">Previous jobs</h2>
                      <p className="text-sm text-ink-muted">Finished and closed jobs, receipts and ratings.</p>
                    </div>
                    <CustomerPreviousJobs
                      jobs={jobs}
                      bookings={bookings}
                      conversations={conversations}
                      onOpenChat={openChat}
                      onBookAgain={bookAgain}
                      onRate={openRating}
                      onChanged={refresh}
                      focusedJobId={focusedJobId}
                    />
                  </section>
                </section>
              )}

              {tab === 'post' && (
                <PostJob
                  form={form}
                  setForm={setForm}
                  files={files}
                  setFiles={setFiles}
                  onPosted={handlePosted}
                />
              )}
            </div>

            {viewingProviderId && (
              <ProviderDetail
                key={viewingProviderId}
                providerId={viewingProviderId}
                jobs={jobs}
                bookings={bookings}
                onBack={closeProvider}
                onPostJob={startPost}
                onBooked={refresh}
              />
            )}
          </>
        )}
      </div>
      <RateJobPrompt booking={ratingBooking} onClose={dismissRating} onSubmitted={finishRating} />
    </AppShell>
  )
}
