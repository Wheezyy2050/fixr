import { useEffect, useMemo, useState } from 'react'
import {
  ArrowRight,
  BellRing,
  ChevronDown,
  ChevronRight,
  ClipboardList,
  MapPin,
  MessageSquare,
  Navigation,
  ReceiptText,
  Search,
  Wrench,
} from 'lucide-react'
import { api } from './api'
import { TRADES, tradesLabel } from './constants'
import { JOB_STATUS, sentenceCase, titleCase } from './format'
import { SkeletonBlock } from './Skeletons'
import { greetingNow, todayLabel } from './time'
import { tradeMeta } from './tradeMeta'
import { Button } from './ui'
import VerifiedProBadge from './VerifiedProBadge'

const inProgressStatuses = ['BOOKED', 'ON_THE_WAY', 'IN_PROGRESS']
/* Four columns × two rows; the remaining trades open with View all. */
const GRID_SIZE = 8

const statusName = (status) => JOB_STATUS[status]?.[0] ?? status

/* One short-label trade tile. The label wraps instead of clipping at 360px. */
function TradeTile({ trade, onSelect, tabIndex = 0 }) {
  const { Icon } = tradeMeta(trade.value)
  return (
    <li className="min-w-0">
      <button
        type="button"
        tabIndex={tabIndex}
        onClick={() => onSelect(trade.value)}
        className={`trade-card group flex h-full min-h-16 w-full flex-col items-center justify-center gap-1.5 rounded-sm border border-line bg-surface p-1.5 text-center hover:bg-surface-soft trade-${trade.value.toLowerCase()}`}
      >
        <span className={`trade-icon-badge size-8 trade-${trade.value.toLowerCase()}`}>
          <Icon
            className="trade-icon size-5 shrink-0 text-ink"
            strokeWidth={1.75}
            aria-hidden="true"
          />
        </span>
        <span className="w-full break-words text-[10px] font-medium leading-tight text-ink sm:text-[11px]">
          {trade.label}
        </span>
      </button>
    </li>
  )
}

/*
 * The customer's compact landing hub: area + search up top, a 4-column trade
 * grid, one slim ongoing-job strip and the real nearby provider list.
 */
export default function CustomerHome({
  _me,
  jobs,
  bookings,
  pendingRatings = [],
  unreadNotifications = 0,
  unreadMessages = 0,
  onOpenNotifications,
  onRateJob,
  loading,
  onNavigate,
  onPostTrade,
  onBrowseTrade,
  onOpenProvider,
}) {
  const [query, setQuery] = useState('')
  const [showAllTrades, setShowAllTrades] = useState(false)
  const [prosData, setProsData] = useState({ key: '', items: [], error: '' })
  const [prosAttempt, setProsAttempt] = useState(0)

  /* The last area the customer used, read from their own jobs. */
  const savedArea = useMemo(
    () => jobs.find((job) => job.area?.trim())?.area.trim() ?? '',
    [jobs]
  )
  /* Identifies the current provider request, so stale results never render. */
  const prosKey = `${savedArea}|${prosAttempt}`

  useEffect(() => {
    let cancelled = false
    const key = `${savedArea}|${prosAttempt}`
    const params = new URLSearchParams({ page: '0', size: '6' })
    if (savedArea) params.set('area', savedArea)
    api(`/providers?${params}`)
      .then((data) => {
        if (!cancelled) {
          setProsData({
            key,
            items: Array.isArray(data?.items) ? data.items : [],
            error: '',
          })
        }
      })
      .catch(() => {
        if (!cancelled) {
          setProsData({ key, items: [], error: "We couldn't load nearby pros." })
        }
      })
    return () => {
      cancelled = true
    }
  }, [savedArea, prosAttempt])

  const prosLoading = prosData.key !== prosKey
  const pros = prosData.items
  const prosError = prosData.error

  const needle = query.trim().toLowerCase()

  const matchingTrades = useMemo(
    () =>
      TRADES.filter((trade) => {
        if (!needle) return true
        const { hint } = tradeMeta(trade.value)
        return (
          trade.label.toLowerCase().includes(needle) ||
          hint.toLowerCase().includes(needle)
        )
      }),
    [needle]
  )

  const primaryTrades = needle ? matchingTrades : TRADES.slice(0, GRID_SIZE)
  const moreTrades = needle ? [] : TRADES.slice(GRID_SIZE)

  const visiblePros = useMemo(() => {
    if (!needle) return pros
    return pros.filter((p) =>
      [p.fullName, p.area, p.bio, tradesLabel(p)].some((value) =>
        (value ?? '').toLowerCase().includes(needle)
      )
    )
  }, [pros, needle])

  /* One slim strip: the most urgent thing on an active job, if any. */
  const quotesByJob = jobs
    .map((job) => ({
      job,
      quotes: bookings.filter((b) => b.jobId === job.id && b.status === 'QUOTED'),
    }))
    .filter((entry) => entry.quotes.length > 0)
  const liveJobs = jobs.filter((job) => inProgressStatuses.includes(job.status))
  const waitingJobs = jobs.filter((job) => job.status === 'OPEN')

  let ongoing = null
  if (quotesByJob.length > 0) {
    const { job, quotes } = quotesByJob[0]
    ongoing = {
      Icon: ReceiptText,
      status: `${quotes.length} quote${quotes.length === 1 ? '' : 's'} waiting`,
      title: sentenceCase(job.title),
      cta: 'Review quotes',
    }
  } else if (liveJobs.length > 0) {
    const job = liveJobs[0]
    ongoing = {
      Icon: job.status === 'IN_PROGRESS' ? Wrench : Navigation,
      status: statusName(job.status),
      title: sentenceCase(job.title),
      cta: 'Track job',
    }
  } else if (waitingJobs.length > 0) {
    const job = waitingJobs[0]
    ongoing = {
      Icon: ClipboardList,
      status: 'Waiting for pros',
      title: sentenceCase(job.title),
      cta: 'View job',
    }
  }
  const OngoingIcon = ongoing?.Icon

  return (
    <div className="space-y-5">
      {pendingRatings.length > 0 && (
        <section className="flex min-w-0 flex-wrap items-center justify-between gap-3 rounded-md border border-accent/30 bg-surface p-4" aria-label="Rating reminder">
          <div className="min-w-0">
            <p className="font-semibold">How was {pendingRatings[0].providerName || 'your pro'}?</p>
            <p className="break-words text-sm text-ink-muted">
              Rate {sentenceCase(pendingRatings[0].jobTitle)} when you have a moment.
            </p>
          </div>
          <Button className="shrink-0" onClick={() => onRateJob?.(pendingRatings[0])}>
            Rate {pendingRatings[0].providerName || 'your pro'}
          </Button>
        </section>
      )}

      {/* Quiet area header plus one search field that filters trades and pros. */}
      <section aria-label="Your area and search" className="space-y-2">
        <div className="flex flex-wrap items-center justify-between gap-x-3 gap-y-1">
          <button
            type="button"
            onClick={() => onNavigate('find')}
            className="inline-flex min-h-12 items-center gap-1.5 text-sm font-semibold text-ink transition-colors duration-200 hover:text-accent"
          >
            <MapPin className="size-4 shrink-0 text-ink-muted" aria-hidden="true" />
            <span className="max-w-[200px] truncate">
              {savedArea ? titleCase(savedArea) : 'Set your area'}
            </span>
            <ChevronRight className="size-4 shrink-0 text-ink-muted" aria-hidden="true" />
          </button>
          <p className="text-xs text-ink-muted">
            {greetingNow()} &middot; {todayLabel()}
          </p>
        </div>

        <div className="relative">
          <Search
            className="pointer-events-none absolute start-3 top-1/2 size-5 -translate-y-1/2 text-ink-muted"
            aria-hidden="true"
          />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search trades or pros"
            aria-label="Search trades or pros"
            className="min-h-12 w-full rounded-md border border-control bg-surface py-3 pe-4 ps-11 text-base text-ink transition-[border-color,box-shadow] duration-200 placeholder:text-ink-muted/70 hover:border-ink/60 focus:border-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/25"
          />
        </div>
      </section>

      {/* Same clean summary rows as Provider Home, scoped to this customer. */}
      {(unreadMessages > 0 || unreadNotifications > 0) && (
        <div className="space-y-2">
          {unreadMessages > 0 && (
            <button
              type="button"
              onClick={() => onNavigate('jobs')}
              className="flex w-full items-center gap-3 rounded-sm border border-line bg-surface p-3 text-left transition-colors duration-200 hover:border-ink hover:bg-surface-soft"
            >
              <span className="grid size-11 shrink-0 place-items-center rounded-sm bg-surface text-ink">
                <MessageSquare className="size-5" aria-hidden="true" />
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-semibold">
                  {unreadMessages} unread message{unreadMessages === 1 ? '' : 's'}
                </span>
                <span className="mt-0.5 block text-xs text-ink-muted">
                  Replies from your pros are waiting.
                </span>
              </span>
              <span className="rounded-sm bg-surface-soft px-2 py-0.5 text-[11px] font-semibold tabular-nums text-ink-muted ring-1 ring-line">
                {unreadMessages > 99 ? '99+' : unreadMessages}
              </span>
            </button>
          )}
          {unreadNotifications > 0 && (
            <button
              type="button"
              onClick={onOpenNotifications}
              className="flex w-full items-center gap-3 rounded-sm border border-line bg-surface p-3 text-left transition-colors duration-200 hover:border-ink hover:bg-surface-soft"
            >
              <span className="grid size-11 shrink-0 place-items-center rounded-sm bg-surface text-ink">
                <BellRing className="size-5" aria-hidden="true" />
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-sm font-semibold">
                  {unreadNotifications} unread notification{unreadNotifications === 1 ? '' : 's'}
                </span>
                <span className="mt-0.5 block text-xs text-ink-muted">
                  New job alerts and updates from Fixr.
                </span>
              </span>
              <span className="rounded-sm bg-surface-soft px-2 py-0.5 text-[11px] font-semibold tabular-nums text-ink-muted ring-1 ring-line">
                {unreadNotifications > 99 ? '99+' : unreadNotifications}
              </span>
            </button>
          )}
        </div>
      )}

      {/* 4×2 trade grid. A tap keeps the quick-pick flow into Post a job. */}
      <section aria-labelledby="trades-title" className="space-y-1">
        <h2 id="trades-title" className="text-base font-semibold tracking-tight">
          What do you need?
        </h2>

        {matchingTrades.length === 0 ? (
          <p className="text-sm text-ink-muted">
            No trade matches &ldquo;{query.trim()}&rdquo;.{' '}
            <button
              type="button"
              onClick={() => setQuery('')}
              className="font-medium text-accent underline-offset-4 hover:underline"
            >
              Clear search
            </button>
          </p>
        ) : (
          <>
            <ul className="grid grid-cols-4 gap-2">
              {primaryTrades.map((trade) => (
                <TradeTile key={trade.value} trade={trade} onSelect={onPostTrade} />
              ))}
            </ul>

            {moreTrades.length > 0 && (
              <div
                id="more-trades"
                aria-hidden={!showAllTrades}
                className={`grid overflow-hidden transition-[grid-template-rows,opacity] duration-200 ease-[var(--motion-ease-standard)] ${
                  showAllTrades ? 'grid-rows-[1fr] opacity-100' : 'grid-rows-[0fr] opacity-0'
                }`}
              >
                <div className="overflow-hidden">
                  <ul className="grid grid-cols-4 gap-2 pt-2">
                    {moreTrades.map((trade) => (
                      <TradeTile
                        key={trade.value}
                        trade={trade}
                        onSelect={onPostTrade}
                        tabIndex={showAllTrades ? 0 : -1}
                      />
                    ))}
                  </ul>
                </div>
              </div>
            )}

            <div className="flex flex-wrap items-center justify-between gap-x-2">
              {moreTrades.length > 0 && (
                <button
                  type="button"
                  aria-expanded={showAllTrades}
                  aria-controls="more-trades"
                  onClick={() => setShowAllTrades((value) => !value)}
                  className="inline-flex min-h-12 items-center gap-1 text-sm font-medium text-ink-muted transition-colors duration-200 hover:text-ink"
                >
                  {showAllTrades ? 'Show less' : `View all ${TRADES.length} trades`}
                  <ChevronDown
                    className={`size-4 transition-transform duration-200 ${showAllTrades ? 'rotate-180' : ''}`}
                    aria-hidden="true"
                  />
                </button>
              )}
              <button
                type="button"
                onClick={() =>
                  onBrowseTrade(matchingTrades.length === 1 ? matchingTrades[0].value : '')
                }
                className="ms-auto inline-flex min-h-12 items-center gap-1 text-sm font-medium text-accent transition-colors duration-200 hover:text-accent-hover"
              >
                Browse pros
                <ArrowRight className="size-4" aria-hidden="true" />
              </button>
            </div>
          </>
        )}
      </section>

      {/* One slim ongoing-job strip, omitted cleanly when nothing is active. */}
      {loading ? (
        <SkeletonBlock className="h-14 w-full" />
      ) : ongoing ? (
        <button
          type="button"
          onClick={() => onNavigate('jobs')}
          className="group flex min-h-12 w-full items-center gap-3 rounded-md border border-line bg-surface px-3 py-2 text-left transition-colors duration-200 hover:border-ink"
        >
          <span className="grid size-9 shrink-0 place-items-center rounded-sm bg-surface-soft text-ink">
            <OngoingIcon className="size-4" aria-hidden="true" />
          </span>
          <span className="min-w-0 flex-1">
            <span className="block truncate text-xs font-medium text-ink-muted">
              {ongoing.status}
            </span>
            <span className="block truncate text-sm font-semibold text-ink">
              {ongoing.title}
            </span>
          </span>
          <span className="hidden shrink-0 text-xs font-medium text-accent sm:block">
            {ongoing.cta}
          </span>
          <ChevronRight
            className="size-4 shrink-0 text-ink-muted transition-transform duration-200 group-hover:translate-x-0.5"
            aria-hidden="true"
          />
        </button>
      ) : null}

      {/* Nearby pros: the real provider list, filtered by the same search. */}
      <section aria-labelledby="nearby-title" className="space-y-3">
        <div className="flex flex-wrap items-end justify-between gap-2">
          <div className="min-w-0">
            <h2 id="nearby-title" className="text-base font-semibold tracking-tight">
              Nearby pros
            </h2>
            <p className="truncate text-xs text-ink-muted">
              {savedArea ? `Tradespeople in ${titleCase(savedArea)}` : 'Tradespeople on Fixr'}
            </p>
          </div>
          <button
            type="button"
            onClick={() => onNavigate('find')}
            className="inline-flex min-h-12 shrink-0 items-center gap-1 text-sm font-medium text-accent transition-colors duration-200 hover:text-accent-hover"
          >
            See all
            <ArrowRight className="size-4" aria-hidden="true" />
          </button>
        </div>

        {prosLoading ? (
          <div className="grid gap-2 sm:grid-cols-2" aria-hidden="true">
            <SkeletonBlock className="h-28 w-full" />
            <SkeletonBlock className="h-28 w-full" />
          </div>
        ) : prosError ? (
          <div className="rounded-md border border-line bg-surface p-4 text-sm text-ink-muted">
            {prosError}{' '}
            <button
              type="button"
              onClick={() => setProsAttempt((n) => n + 1)}
              className="font-medium text-accent underline-offset-4 hover:underline"
            >
              Try again
            </button>
          </div>
        ) : visiblePros.length === 0 ? (
          <div className="rounded-md border border-line bg-surface p-4 text-sm text-ink-muted">
            {needle ? (
              <>
                No pros match &ldquo;{query.trim()}&rdquo;.{' '}
                <button
                  type="button"
                  onClick={() => setQuery('')}
                  className="font-medium text-accent underline-offset-4 hover:underline"
                >
                  Clear search
                </button>
              </>
            ) : (
              <>
                No pros listed here yet.{' '}
                <button
                  type="button"
                  onClick={() => onNavigate('find')}
                  className="font-medium text-accent underline-offset-4 hover:underline"
                >
                  Browse all pros
                </button>
              </>
            )}
          </div>
        ) : (
          <ul className="grid gap-2 sm:grid-cols-2">
            {visiblePros.slice(0, 4).map((p) => (
              <li key={p.id} className="min-w-0">
                <div className="flex h-full flex-col gap-2 rounded-md border border-line bg-surface p-3">
                  <div className="min-w-0 space-y-0.5">
                    <div className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
                      <h3 className="min-w-0 truncate text-sm font-semibold">{p.fullName}</h3>
                      <VerifiedProBadge provider={p} compact />
                    </div>
                    <p className="truncate text-xs text-ink-muted">
                      {tradesLabel(p)} &middot; {titleCase(p.area)}
                    </p>
                    {p.bio && (
                      <p className="line-clamp-2 text-xs leading-5 text-ink-muted">{p.bio}</p>
                    )}
                  </div>
                  <Button
                    variant="secondary"
                    className="mt-auto w-full"
                    onClick={() => onOpenProvider(p.id)}
                  >
                    View profile
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
