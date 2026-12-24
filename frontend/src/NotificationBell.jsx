import { useCallback, useEffect, useRef, useState } from 'react'
import { Bell } from 'lucide-react'
import { api, getToken } from './api'
import { tradeLabel } from './constants'
import { formatDateTime, titleCase } from './format'
import { usePolling } from './hooks'
import Sheet from './sheet'
import { LoadingRegion, SkeletonBlock } from './Skeletons'
import { Alert, Button, Card, IconButton } from './ui'

/*
 * Header bell with an unread count and a slide-over list. Marks read one at
 * a time or all at once; customers can also clear one or all of their own
 * notifications. Every local change is broadcast as
 * 'fixr:notifications-changed' so the dashboard summary row updates at once,
 * and dashboard polls arrive back as 'fixr:notifications-updated'.
 */
export default function NotificationBell({ role } = {}) {
  const isCustomer = role === 'CUSTOMER'
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [open, setOpen] = useState(false)
  const [busyId, setBusyId] = useState(null)
  const [markingAll, setMarkingAll] = useState(false)
  const [clearingAll, setClearingAll] = useState(false)
  const [actionError, setActionError] = useState('')
  /* Monotonic load sequence + token snapshot: a poll that started for a
   * prior user (logout/account switch) must never overwrite this user's
   * list or unread badge when it resolves late. */
  const loadSeq = useRef(0)
  /* Latest list for async mutations, so a poll landing mid-request cannot
   * make the confirmed update resurrect or drop a row. */
  const itemsRef = useRef([])

  useEffect(() => {
    itemsRef.current = items
  }, [items])

  const load = useCallback(async ({ quiet = false } = {}) => {
    const tokenAtStart = getToken()
    const seq = ++loadSeq.current
    const isStale = () => seq !== loadSeq.current || getToken() !== tokenAtStart
    try {
      const data = await api('/notifications')
      if (isStale()) return
      setItems(data)
      setError('')
    } catch {
      if (isStale()) return
      if (!quiet) setError("We couldn't load your notifications. Try again.")
    } finally {
      if (!isStale()) setLoading(false)
    }
  }, [])

  useEffect(() => {
    let cancelled = false
    const tokenAtStart = getToken()
    const seq = ++loadSeq.current
    const isStale = () => cancelled || seq !== loadSeq.current || getToken() !== tokenAtStart
    api('/notifications')
      .then((data) => {
        if (isStale()) return
        setItems(data)
        setError('')
      })
      .catch(() => {
        if (!isStale()) setError("We couldn't load your notifications. Try again.")
      })
      .finally(() => {
        if (!isStale()) setLoading(false)
      })
    return () => {
      cancelled = true
      loadSeq.current += 1
    }
  }, [])

  /* Same 6s cadence as the dashboards, so the badge lands with the job card. */
  usePolling(() => load({ quiet: true }), 6000)

  /* Dashboard polls publish their fresh list; take it (invalidating any bell
   * load still in flight) instead of waiting for our own next tick. */
  useEffect(() => {
    const onUpdated = (event) => {
      const next = event.detail?.items
      if (!Array.isArray(next) || !getToken()) return
      loadSeq.current += 1
      setItems(next)
      setError('')
    }
    window.addEventListener('fixr:notifications-updated', onUpdated)
    return () => window.removeEventListener('fixr:notifications-updated', onUpdated)
  }, [])

  function notifyChanged(next) {
    window.dispatchEvent(new CustomEvent('fixr:notifications-changed', {
      detail: { items: next },
    }))
  }

  /* The provider home can ask the header bell to open its sheet. */
  useEffect(() => {
    const openFromHome = () => {
      setOpen(true)
      load()
    }
    window.addEventListener('fixr:open-notifications', openFromHome)
    return () => window.removeEventListener('fixr:open-notifications', openFromHome)
  }, [load])

  async function markRead(id) {
    if (busyId !== null || markingAll || clearingAll) return false
    const tokenAtStart = getToken()
    loadSeq.current += 1
    setBusyId(id)
    setActionError('')
    try {
      const updated = await api(`/notifications/${id}/read`, { method: 'POST' })
      if (getToken() !== tokenAtStart) return false
      /* Invalidate loads started before/during the mutation so a late poll
       * cannot resurrect the unread state over this confirmed update. */
      loadSeq.current += 1
      const next = itemsRef.current.map((n) => (n.id === updated.id ? updated : n))
      setItems(next)
      notifyChanged(next)
      return true
    } catch {
      if (getToken() === tokenAtStart) {
        setActionError("We couldn't mark that as read. Try again.")
      }
      return false
    } finally {
      setBusyId(null)
    }
  }

  async function markAllRead() {
    if (busyId !== null || markingAll || clearingAll) return
    const tokenAtStart = getToken()
    loadSeq.current += 1
    setMarkingAll(true)
    setActionError('')
    try {
      await api('/notifications/read-all', { method: 'POST' })
      if (getToken() !== tokenAtStart) return
      loadSeq.current += 1
      const next = itemsRef.current.map((n) => ({ ...n, read: true }))
      setItems(next)
      notifyChanged(next)
    } catch {
      if (getToken() === tokenAtStart) {
        setActionError("We couldn't mark notifications as read. Try again.")
      }
    } finally {
      setMarkingAll(false)
    }
  }

  async function clearNotification(id) {
    if (busyId !== null || markingAll || clearingAll) return
    const tokenAtStart = getToken()
    loadSeq.current += 1
    setBusyId(id)
    setActionError('')
    try {
      await api(`/notifications/${id}`, { method: 'DELETE' })
      if (getToken() !== tokenAtStart) return
      loadSeq.current += 1
      const next = itemsRef.current.filter((n) => n.id !== id)
      setItems(next)
      notifyChanged(next)
    } catch {
      if (getToken() === tokenAtStart) {
        setActionError("We couldn't clear that notification. Try again.")
      }
    } finally {
      setBusyId(null)
    }
  }

  async function clearAllNotifications() {
    if (busyId !== null || markingAll || clearingAll) return
    const tokenAtStart = getToken()
    loadSeq.current += 1
    setClearingAll(true)
    setActionError('')
    try {
      await api('/notifications', { method: 'DELETE' })
      if (getToken() !== tokenAtStart) return
      loadSeq.current += 1
      setItems([])
      notifyChanged([])
    } catch {
      if (getToken() === tokenAtStart) {
        setActionError("We couldn't clear your notifications. Try again.")
      }
    } finally {
      setClearingAll(false)
    }
  }

  /*
   * Completed jobs, reviews and Verified Pro changes belong with Previous
   * jobs (Profile). Everything else is an active request: Customer "My jobs"
   * / Provider "Requests". Each dashboard listens for its matching event.
   */
  const goesToPreviousJobs = (notification) =>
    notification.jobStatus === 'COMPLETED'
    || /review|verified pro/i.test(notification.title ?? '')

  async function openNotification(notification) {
    const marked = notification.read || await markRead(notification.id)
    if (!marked) return
    setOpen(false)
    window.dispatchEvent(new CustomEvent(
      goesToPreviousJobs(notification) ? 'fixr:open-previous-jobs' : 'fixr:open-active-jobs',
      { detail: { jobId: notification.jobId } }
    ))
  }

  const unread = items.filter((n) => !n.read).length

  return (
    <>
      <IconButton
        label={unread > 0 ? `Notifications, ${unread} unread` : 'Notifications'}
        aria-haspopup="dialog"
        aria-expanded={open}
        onClick={() => {
          setOpen(true)
          load()
        }}
      >
        <span className="relative inline-flex">
          <Bell className="size-5" aria-hidden="true" />
          {unread > 0 && (
            <span
              aria-hidden="true"
              className="absolute -right-1.5 -top-1.5 flex h-4 min-w-4 items-center justify-center rounded-[4px] bg-accent px-1 text-[10px] font-semibold leading-none text-white ring-2 ring-surface"
            >
              {unread > 99 ? '99+' : unread}
            </span>
          )}
        </span>
      </IconButton>

      <Sheet open={open} onClose={() => setOpen(false)} title="Notifications">
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <p className="text-sm text-ink-muted" aria-live="polite">
              {unread > 0 ? `${unread} unread` : 'All caught up'}
            </p>
            <div className="flex flex-wrap gap-2">
              {unread > 0 && (
                <Button
                  variant="secondary"
                  aria-busy={markingAll}
                  disabled={busyId !== null || markingAll || clearingAll}
                  onClick={markAllRead}
                >
                  {markingAll ? 'Marking…' : 'Mark all read'}
                </Button>
              )}
              {isCustomer && items.length > 0 && (
                <Button
                  variant="secondary"
                  aria-busy={clearingAll}
                  disabled={busyId !== null || markingAll || clearingAll}
                  onClick={clearAllNotifications}
                >
                  {clearingAll ? 'Clearing…' : 'Clear all'}
                </Button>
              )}
              <Button
                variant="secondary"
                disabled={busyId !== null || markingAll || clearingAll}
                onClick={() => load()}
              >
                Refresh
              </Button>
            </div>
          </div>

          {actionError && <Alert>{actionError}</Alert>}
          {error && (
            <div className="space-y-2">
              <Alert>{error}</Alert>
              <Button variant="secondary" onClick={() => load()}>Try again</Button>
            </div>
          )}

          {loading && items.length === 0 ? (
            <LoadingRegion label="Loading notifications" className="space-y-3">
              {[0, 1, 2].map((i) => (
                <div key={i} className="space-y-2 rounded-md border border-line p-4">
                  <SkeletonBlock className="h-4 w-2/3" />
                  <SkeletonBlock className="h-4 w-full" />
                  <SkeletonBlock className="h-3 w-1/2" />
                </div>
              ))}
            </LoadingRegion>
          ) : items.length === 0 ? (
            <Card className="space-y-1 text-center">
              <h3 className="text-base font-semibold">No notifications yet.</h3>
              <p className="text-sm text-ink-muted">Job alerts and updates appear here.</p>
            </Card>
          ) : (
            <ul className="space-y-3">
              {items.map((n) => (
                <li
                  key={n.id}
                  className={`space-y-2 rounded-md border p-4 ${
                    n.read ? 'border-line bg-surface' : 'border-accent bg-accent-soft'
                  }`}
                >
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0 space-y-1">
                      <p className="font-semibold">{n.title}</p>
                      <p className="break-words text-sm leading-6 text-ink-muted">{n.message}</p>
                      <p className="text-xs text-ink-muted">
                        {tradeLabel(n.tradeCategory)} &middot; {titleCase(n.jobArea)} &middot;{' '}
                        {formatDateTime(n.createdAt)}
                      </p>
                    </div>
                    <div className="flex shrink-0 items-start gap-1">
                      {!n.read && (
                        <span className="mt-2.5 shrink-0">
                          <span aria-hidden="true" className="block size-2.5 rounded-full bg-accent" />
                          <span className="sr-only">Unread</span>
                        </span>
                      )}
                      {isCustomer && (
                        <button
                          type="button"
                          aria-label="Clear notification"
                          title="Clear notification"
                          aria-busy={busyId === n.id}
                          disabled={busyId !== null || markingAll || clearingAll}
                          onClick={() => clearNotification(n.id)}
                          className="grid size-8 shrink-0 place-items-center rounded-sm text-lg leading-none text-ink-muted transition-colors duration-200 hover:bg-surface-soft hover:text-ink focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/25 disabled:opacity-50"
                        >
                          <span aria-hidden="true">&times;</span>
                        </button>
                      )}
                    </div>
                  </div>
                  <Button
                    variant="secondary"
                    className="w-full"
                    aria-busy={busyId === n.id}
                    disabled={busyId !== null || markingAll || clearingAll}
                    onClick={() => openNotification(n)}
                  >
                    {busyId === n.id
                      ? 'Opening…'
                      : goesToPreviousJobs(n)
                        ? 'View in Previous jobs'
                        : 'Open active job'}
                  </Button>
                </li>
              ))}
            </ul>
          )}
        </div>
      </Sheet>
    </>
  )
}
