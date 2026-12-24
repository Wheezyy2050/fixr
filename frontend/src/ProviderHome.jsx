import {
  ArrowRight,
  BellRing,
  Briefcase,
  ChevronRight,
  CheckCircle2,
  Inbox,
  Lock,
  MessageSquare,
  User,
} from 'lucide-react'
import { bookingAction, summarizeProviderActions } from './actionState'
import { tradeLabel, tradesLabel } from './constants'
import {
  BOOKING_STATUS,
  formatCurrency,
  postedText,
  sentenceCase,
  titleCase,
} from './format'
import { ActionDot, Button, SegmentedControl, StatStrip } from './ui'

const AVAILABILITY = [
  { value: 'ONLINE', label: 'Online' },
  { value: 'BUSY', label: 'Busy' },
  { value: 'OFF_DUTY', label: 'Off-duty' },
]

/*
 * The provider's single landing hub. Action dots are strictly trade-aware:
 * open jobs outside the provider's trades never get one and stay in the muted
 * browse-only list at the bottom. The green #16A34A dot is reserved for
 * actionable matching-trade items only.
 */
export default function ProviderHome({
  _me,
  profile,
  hasProfile,
  availability,
  onAvailabilityChange,
  bookings,
  conversations,
  openJobs,
  notifications,
  metrics,
  onNavigate,
  onOpenNotifications,
}) {
  const trades = hasProfile ? profile.trades : []
  /* Same rule as ProviderDashboard's sidebar badge and Active stat: only
   * unread messages on active requests count. Finished/closed jobs never
   * inflate the Requests card ("2 need a reply" vs a sidebar/Active of 1). */
  const activeRequestJobIds = new Set(
    bookings
      .filter((booking) =>
        ['PENDING', 'QUOTED', 'ACCEPTED'].includes(booking.status)
        && !['COMPLETED', 'CANCELLED', 'DISPUTED', 'CLOSED'].includes(booking.jobStatus))
      .map((booking) => booking.jobId)
  )
  const unreadMessages = conversations.reduce(
    (total, c) => total + (activeRequestJobIds.has(c.jobId) ? (c.unreadCount ?? 0) : 0),
    0
  )
  const unreadNotifications = notifications.filter((n) => !n.read).length
  const summary = summarizeProviderActions({
    bookings,
    openJobs,
    trades,
    unreadMessages,
    unreadNotifications,
  })

  const hasAnything =
    summary.homeActions > 0 || summary.actionableBookings.length > 0 || !hasProfile

  return (
    <div className="space-y-4">
      {/* Compact header bar: title + trades subtitle left, availability switcher right. */}
      <section className="space-y-1">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="min-w-0">
            <h2 className="text-xl font-semibold tracking-tight">Home</h2>
            {hasProfile ? (
              <p className="text-sm text-ink-muted">{tradesLabel(profile)}</p>
            ) : (
              <p className="text-sm text-ink-muted">
                Finish your profile to appear in search
              </p>
            )}
          </div>
          {hasProfile && (
            <SegmentedControl
              compact
              label="Availability"
              value={availability}
              onChange={onAvailabilityChange}
              options={AVAILABILITY}
            />
          )}
        </div>
      </section>

      {/* Quiet stat strip: one horizontal row, vertical hairlines, no floating cards. */}
      <section aria-labelledby="stats-title">
        <StatStrip
          items={[
            { label: 'Needs action', value: summary.homeActions },
            { label: 'Active', value: metrics.activeJobs },
            { label: 'Completed', value: metrics.completedJobs },
            {
              label: 'Quoted value',
              value: metrics.hasQuoteValue ? formatCurrency(metrics.quotedValue) : '—',
            },
            { label: 'Avg rating', value: metrics.rating },
          ]}
        />
      </section>

      {/* Needs your action: queue-first, flat rows above the fold. */}
      <section aria-labelledby="provider-action-title" className="space-y-3">
        <div className="flex flex-wrap items-end justify-between gap-2">
          <div className="min-w-0">
            <h2 id="provider-action-title" className="text-lg font-semibold tracking-tight">
              Needs your action
            </h2>
            <p className="text-sm text-ink-muted">
              Requests and open jobs that are waiting on you.
            </p>
          </div>
          {summary.requestActions > 0 && (
            <Button variant="secondary" onClick={() => onNavigate('requests')}>
              All requests
              <ArrowRight className="size-4" aria-hidden="true" />
            </Button>
          )}
        </div>

        {!hasProfile && (
          <button
            type="button"
            onClick={() => onNavigate('profile')}
            className="flex w-full items-center gap-3 rounded-sm border border-line bg-surface p-3 text-left transition-colors duration-200 hover:border-ink hover:bg-surface-soft"
          >
            <span className="grid size-11 shrink-0 place-items-center rounded-sm bg-surface text-ink">
              <User className="size-5" aria-hidden="true" />
            </span>
            <span className="min-w-0 flex-1">
              <span className="block text-sm font-semibold">Finish your profile</span>
              <span className="mt-0.5 block text-xs leading-5 text-ink-muted">
                Add your trades and area so customers can find and book you.
              </span>
            </span>
            <ChevronRight className="size-4 shrink-0 text-ink-muted" aria-hidden="true" />
          </button>
        )}

        {summary.actionableBookings.length > 0 && (
          <div className="border-t border-line pt-3">
            <ul className="space-y-0">
              {summary.actionableBookings.slice(0, 3).map((booking) => {
                const action = bookingAction(booking)
                const [label] = BOOKING_STATUS[booking.status] ?? [booking.status, '']
                return (
                  <li key={booking.id} className="border-b border-line pb-3 pt-3 last:border-0 last:pb-0">
                    <button
                      type="button"
                      onClick={() => onNavigate('requests')}
                      className="flex w-full items-start gap-3 text-left"
                    >
                      <span className="grid size-11 shrink-0 place-items-center rounded-sm bg-surface text-ink">
                        <Inbox className="size-5" aria-hidden="true" />
                      </span>
                      <span className="min-w-0 flex-1 space-y-1">
                        <span className="flex flex-wrap items-center gap-x-2 gap-y-1">
                          <span className="truncate text-sm font-semibold">
                            {sentenceCase(booking.jobTitle)}
                          </span>
                          <ActionDot />
                        </span>
                        <span className="block text-xs leading-5 text-ink-muted">
                          {label} · {booking.customerName}
                        </span>
                        <span className="block text-xs font-semibold text-accent">
                          {action?.label ?? 'Open the request'}
                        </span>
                      </span>
                      <span className="hidden shrink-0 items-center gap-1 text-sm font-medium text-accent sm:inline-flex">
                        {action?.cta ?? 'Open'}
                        <ArrowRight
                          className="size-4 transition-transform duration-200 group-hover:translate-x-0.5"
                          aria-hidden="true"
                        />
                      </span>
                      <ChevronRight className="size-4 shrink-0 text-ink-muted sm:hidden" aria-hidden="true" />
                    </button>
                  </li>
                )
              })}
            </ul>
          </div>
        )}

        {unreadMessages > 0 && (
          <button
            type="button"
            onClick={() => onNavigate('requests')}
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
                Customers are waiting on a reply.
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

        {summary.matchingJobs.length > 0 && (
          <div className="border-t border-line pt-3">
            <div className="flex items-center justify-between gap-2 pb-1">
              <p className="text-sm font-semibold text-ink">Open jobs in your trades</p>
              <button
                type="button"
                onClick={() => onNavigate('open')}
                className="inline-flex min-h-12 items-center gap-1 text-sm font-medium text-accent transition-colors duration-200 hover:text-accent-hover"
              >
                View board
                <ArrowRight className="size-4" aria-hidden="true" />
              </button>
            </div>
            <ul>
              {summary.matchingJobs.slice(0, 3).map((job) => {
                return (
                  <li key={job.id} className="border-b border-line last:border-0">
                    <button
                      type="button"
                      onClick={() => onNavigate('open')}
                      className="group flex w-full items-center gap-3 py-3 text-left"
                    >
                      <ActionDot />
                      <span className="min-w-0 flex-1">
                        <span className="block truncate text-sm font-medium text-ink">
                          {sentenceCase(job.title)}
                        </span>
                        <span className="block truncate text-xs text-ink-muted">
                          {tradeLabel(job.trade)} · {titleCase(job.area)} · {postedText(job.createdAt)}
                        </span>
                      </span>
                      <ChevronRight className="size-4 shrink-0 text-ink-muted" aria-hidden="true" />
                    </button>
                  </li>
                )
              })}
            </ul>
          </div>
        )}

        {!hasAnything && summary.homeActions === 0 && (
          <div className="rounded-sm border border-line bg-surface p-5 text-center">
            <div className="mx-auto grid size-11 place-items-center rounded-sm bg-surface-soft text-ink">
              <CheckCircle2 className="size-5" aria-hidden="true" />
            </div>
            <h3 className="mt-2 text-base font-semibold">You're all caught up</h3>
            <p className="mt-0.5 text-sm text-ink-muted">
              New requests and matching open jobs will appear here.
            </p>
          </div>
        )}
      </section>

      {/* One-click hub */}
      <section aria-label="Provider shortcuts" className="grid grid-cols-1 gap-2.5 sm:grid-cols-3">
        {[
          {
            id: 'open',
            label: 'Open jobs',
            detail: summary.openJobActions
              ? `${summary.openJobActions} in your trades`
              : 'Browse the board',
            Icon: Briefcase,
            badge: summary.openJobActions,
          },
          {
            id: 'requests',
            label: 'Requests',
            detail: summary.requestActions ? `${summary.requestActions} need a reply` : 'Your bookings',
            Icon: Inbox,
            badge: summary.requestActions,
          },
          {
            id: 'profile',
            label: 'My trades & profile',
            detail: hasProfile ? tradesLabel(profile) || 'Edit your trades' : 'Set up your trade',
            Icon: User,
            badge: 0,
          },
        ].map(({ id, label, detail, Icon, badge }) => (
          <button
            key={id}
            type="button"
            onClick={() => onNavigate(id)}
            className="group flex min-h-[84px] flex-col justify-between rounded-sm border border-line bg-surface p-3 text-left transition-colors duration-200 hover:border-ink hover:bg-surface-soft"
          >
            <span className="flex items-center justify-between gap-2">
              <span className="grid size-9 place-items-center rounded-sm bg-surface-soft text-ink transition-colors duration-200 group-hover:bg-accent group-hover:text-white">
                <Icon className="size-[18px]" aria-hidden="true" />
              </span>
              {badge > 0 && (
                <span className="rounded-sm bg-surface-soft px-2 py-0.5 text-[11px] font-semibold tabular-nums text-ink-muted ring-1 ring-line">
                  {badge > 99 ? '99+' : badge}
                </span>
              )}
            </span>
            <span className="mt-2 block text-sm font-semibold leading-tight">{label}</span>
            <span className="block truncate text-[11px] leading-4 text-ink-muted">{detail}</span>
          </button>
        ))}
      </section>

      {/* Browse only: strictly no green dots here. */}
      {summary.otherJobs.length > 0 && (
        <section aria-labelledby="other-trades-title" className="space-y-3">
          <div className="flex flex-wrap items-end justify-between gap-2">
            <div className="min-w-0">
              <h2 id="other-trades-title" className="text-lg font-semibold tracking-tight">
                Other trades{' '}
                <span className="text-sm font-medium text-ink-muted">(browse only)</span>
              </h2>
              <p className="text-sm text-ink-muted">
                Outside your trades. You can look, but not accept or quote.
              </p>
            </div>
            <Button variant="secondary" onClick={() => onNavigate('open')}>
              View board
            </Button>
          </div>
          <ul className="space-y-1 border-t border-line pt-3">
            {summary.otherJobs.slice(0, 3).map((job) => (
              <li key={job.id} className="border-b border-line pb-3 pt-3 last:border-0 last:pb-0">
                <button
                  type="button"
                  onClick={() => onNavigate('open')}
                  className="flex w-full items-center gap-3 rounded-sm border-transparent p-3 text-left hover:bg-surface-soft transition-colors duration-200"
                >
                  <span className="grid size-9 shrink-0 place-items-center rounded-sm border border-line bg-surface text-ink-muted">
                    <Lock className="size-4" aria-hidden="true" />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="block truncate text-sm font-medium text-ink-muted">
                      {sentenceCase(job.title)}
                    </span>
                    <span className="block truncate text-xs text-ink-muted">
                      {tradeLabel(job.trade)} · {titleCase(job.area)} ·{' '}
                      {postedText(job.createdAt)}
                    </span>
                  </span>
                  <ChevronRight className="size-4 shrink-0 text-ink-muted" aria-hidden="true" />
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
