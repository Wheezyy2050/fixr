import { useCallback, useEffect, useState } from 'react'
import { Check, ChevronRight, Minus } from 'lucide-react'
import { api } from './api'
import AppShell from './AppShell'
import { AuthImage } from './photos'
import DisplayNameEditor from './DisplayNameEditor'
import Sheet from './sheet'
import { useDelayedLoading } from './hooks'
import { formatCurrency, formatDateTime } from './format'
import { durationLabel } from './scope'
import {
  ActionDot,
  Alert,
  Button,
  Card,
  Field,
  PageHeader,
  SegmentedControl,
  Select,
  Textarea,
} from './ui'
import { JobCardSkeleton, SkeletonList } from './Skeletons'

const DISPUTE_STATUS_LABEL = {
  OPEN: ['Open', 'Waiting for admin action.'],
  UNDER_REVIEW: ['Under review', 'An admin is looking into it.'],
  RESOLVED: ['Resolved', 'The dispute has been closed.'],
}

const OUTCOMES = [
  { value: 'RESOLVED_FOR_CUSTOMER', label: 'Resolved for customer' },
  { value: 'RESOLVED_FOR_PROVIDER', label: 'Resolved for provider' },
  { value: 'PARTIAL_RESOLUTION', label: 'Partial resolution' },
  { value: 'NO_ACTION', label: 'No action' },
]

const FILTERS = [
  { value: 'ALL', label: 'All' },
  { value: 'OPEN', label: 'Open' },
  { value: 'UNDER_REVIEW', label: 'Under review' },
  { value: 'RESOLVED', label: 'Resolved' },
]

export default function AdminDashboard({ me, onLogout }) {
  const [user, setUser] = useState(me)
  const [tab, setTab] = useState('disputes')
  const [filter, setFilter] = useState('ALL')
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const showSkeleton = useDelayedLoading(loading)
  const [error, setError] = useState('')
  const [detail, setDetail] = useState(null)
  const [detailOpen, setDetailOpen] = useState(false)
  const [busyId, setBusyId] = useState(null)
  const [resolveOutcome, setResolveOutcome] = useState(null)
  const [resolveNote, setResolveNote] = useState('')
  const [resolveError, setResolveError] = useState('')

  const loadDisputes = useCallback(() => {
    setLoading(true)
    setError('')
    const url = filter === 'ALL' ? '/admin/disputes' : `/admin/disputes?status=${filter}`
    api(url)
      .then((data) => {
        setItems(data ?? [])
      })
      .catch(() => {
        setError("We couldn't load the disputes. Refresh the page to try again.")
      })
      .finally(() => {
        setLoading(false)
      })
  }, [filter])

  useEffect(() => {
    let cancelled = false
    const url = filter === 'ALL' ? '/admin/disputes' : `/admin/disputes?status=${filter}`
    api(url)
      .then((data) => {
        if (!cancelled) setItems(data ?? [])
      })
      .catch(() => {
        if (!cancelled) setError("We couldn't load the disputes. Refresh the page to try again.")
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [filter])

  const counts = {
    ALL: items.length,
    OPEN: items.filter((d) => d.status === 'OPEN').length,
    UNDER_REVIEW: items.filter((d) => d.status === 'UNDER_REVIEW').length,
    RESOLVED: items.filter((d) => d.status === 'RESOLVED').length,
  }

  async function openDetail(dispute) {
    setResolveError('')
    setResolveOutcome(null)
    setResolveNote('')
    setDetailOpen(true)
    try {
      const d = await api(`/admin/disputes/${dispute.id}`)
      setDetail(d)
    } catch {
      setError("We couldn't load that dispute.")
    }
  }

  async function review() {
    if (busyId !== null) return
    setBusyId(detail.id)
    try {
      await api(`/admin/disputes/${detail.id}/review`, { method: 'POST' })
      setDetail((cur) => (cur ? { ...cur, status: 'UNDER_REVIEW' } : cur))
      loadDisputes()
    } catch {
      setResolveError("We couldn't mark it under review. Try again.")
    } finally {
      setBusyId(null)
    }
  }

  async function resolve() {
    if (busyId !== null || !resolveOutcome) return
    setResolveError('')
    if (resolveNote.trim() === '') {
      setResolveError('Add a resolution note so the outcome is recorded.')
      return
    }
    setBusyId(detail.id)
    try {
      await api(`/admin/disputes/${detail.id}/resolve`, {
        method: 'POST',
        body: { outcome: resolveOutcome, resolutionNote: resolveNote.trim() },
      })
      setDetailOpen(false)
      setDetail(null)
      loadDisputes()
    } catch (err) {
      setResolveError(
        err.status === 400 ? err.message : "We couldn't resolve the dispute. Try again.",
      )
    } finally {
      setBusyId(null)
    }
  }

  const disputeTab = (
    <section className="space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-sm font-medium text-ink-muted">
            Admin
          </p>
          <h2 className="mt-1 text-xl font-semibold tracking-tight">
            Disputes
          </h2>
          <p className="mt-0.5 text-sm text-ink-muted">
            Customer and provider disputes awaiting your decision.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {FILTERS.map((f) => {
            const active = filter === f.value
            return (
              <button
                key={f.value}
                type="button"
                onClick={() => setFilter(f.value)}
                aria-pressed={active}
                className={`inline-flex min-h-12 items-center justify-center rounded-md border px-3 py-1.5 text-xs font-semibold transition-colors duration-150 ${
                  active
                    ? 'bg-ink text-white'
                    : 'border-line bg-surface text-ink-muted hover:bg-canvas hover:text-ink'
                }`}
              >
                {f.label} <span className="ml-0.5 font-bold tabular-nums">{counts[f.value]}</span>
              </button>
            )
          })}
        </div>
      </div>

      {error && <Alert>{error}</Alert>}
      {showSkeleton && (
        <SkeletonList label="Loading disputes" count={3}>
          <JobCardSkeleton />
        </SkeletonList>
      )}

      {!loading && items.length === 0 && (
        <Card className="space-y-1 text-center">
          <h3 className="text-base font-semibold">No disputes</h3>
          <p className="text-sm text-ink-muted">
            {filter === 'ALL'
              ? 'No disputes have been opened yet.'
              : `No ${filter.toLowerCase()} disputes right now.`}
          </p>
        </Card>
      )}

      {!loading && items.length > 0 && (
        <ul className="space-y-3">
          {items.map((d, index) => {
            const [statusLabel] = DISPUTE_STATUS_LABEL[d.status] ?? [d.status]
            const total =
              Number(d.callOutFee ?? 0) +
              Number(d.labor ?? 0) +
              Number(d.parts ?? 0)
            return (
              <li key={d.id} className={`slide-up-fade stagger-${(index % 3) + 1}`}>
                <Card className="space-y-3" onClick={() => openDetail(d)}>
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <h3 className="min-w-0 flex-1 text-base font-semibold">
                        {d.jobTitle}
                      </h3>
                      <span
                        className={`inline-flex items-center gap-1 rounded-[4px] px-2 py-0.5 text-[10px] font-bold ${disputeStatusClass(d.status)}`}
                      >
                        {statusLabel}
                      </span>
                    </div>
                    <p className="text-sm text-ink-muted">
                      {d.trade} &middot; {d.customerName} &rarr; {d.providerName}
                    </p>
                    <p className="text-sm text-ink-muted">{formatDateTime(d.createdAt)}</p>
                    {d.status === 'OPEN' && (
                      <ActionDot label="Awaiting admin action" showLabel={false} />
                    )}
                  </div>
                  <p className="text-sm leading-6 line-clamp-2">{d.reason}</p>
                  {total > 0 && (
                    <p className="text-sm font-semibold tabular-nums">
                      Quoted total: {formatCurrency(total)}
                    </p>
                  )}
                  <span className="inline-flex items-center gap-1 text-sm font-semibold text-accent">
                    Open
                    <ChevronRight className="size-4" aria-hidden="true" />
                  </span>
                </Card>
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )

  return (
    <AppShell me={user} onLogout={onLogout}>
      <div className="space-y-4">
        <SegmentedControl
          label="Admin workspace"
          value={tab}
          onChange={setTab}
          options={[
            { value: 'disputes', label: 'Disputes' },
          ]}
        />

        {disputeTab}

        {/* Account area */}
        <section className="space-y-4">
          <PageHeader
            eyebrow="Account"
            title="Your profile"
            description="Your display name shows on job cards, requests and receipts."
          />
          <Card className="space-y-3">
            <DisplayNameEditor me={user} onSaved={(updated) => setUser(updated)} />
          </Card>
        </section>
      </div>

      {/* Dispute detail drawer */}
      <Sheet open={detailOpen} onClose={() => setDetailOpen(false)} title={`Dispute #{detail?.id}`}>
        {detail && (
          <DisputeDetailPane
            dispute={detail}
            onReview={review}
            onResolve={resolve}
            busy={busyId === detail.id}
            outcome={resolveOutcome}
            setOutcome={setResolveOutcome}
            note={resolveNote}
            setNote={setResolveNote}
            error={resolveError}
          />
        )}
      </Sheet>
    </AppShell>
  )
}

function DisputeDetailPane({
  dispute,
  onReview,
  onResolve,
  busy,
  outcome,
  setOutcome,
  note,
  setNote,
  error,
}) {
  const [photoPreview, setPhotoPreview] = useState(null)
  const [statusLabel] = DISPUTE_STATUS_LABEL[dispute.status] ?? [dispute.status]

  const messages = dispute.messages ?? []
  const photos = dispute.photos ?? []
  const included = dispute.includedItems ?? []
  const excluded = dispute.excludedItems ?? []
  const duration = durationLabel(dispute.estimatedDurationMinutes)

  return (
    <div className="space-y-4">
      <div className="space-y-1">
        <h2 className="text-lg font-bold tracking-tight">Booking summary</h2>
        <p className="text-sm text-ink-muted">
          Job {dispute.jobId} &middot; Booking {dispute.bookingId}
        </p>
      </div>

      <dl className="grid gap-2 sm:grid-cols-2 sm:gap-4 border border-line rounded-md p-3 bg-surface-soft">
        <dt className="text-sm text-ink-muted">Job</dt>
        <dd className="text-sm font-semibold">{dispute.jobTitle}</dd>
        <dt className="text-sm text-ink-muted">Trade</dt>
        <dd className="text-sm">{dispute.jobTrade}</dd>
        <dt className="text-sm text-ink-muted">Customer</dt>
        <dd className="text-sm">{dispute.customerName}</dd>
        <dt className="text-sm text-ink-muted">Provider</dt>
        <dd className="text-sm">{dispute.providerName}</dd>
        <dt className="text-sm text-ink-muted">Suburb</dt>
        <dd className="text-sm">{dispute.jobArea || '\u2014'}</dd>
        <dt className="text-sm text-ink-muted">Address</dt>
        <dd className="text-sm">{dispute.jobStreetAddress || 'Not shared'}</dd>
        <dt className="text-sm text-ink-muted">Rough duration</dt>
        <dd className="text-sm tabular-nums">{duration || 'Not specified'}</dd>
        <dt className="text-sm text-ink-muted">Dispute status</dt>
        <dd className={`text-sm font-semibold ${disputeStatusClass(dispute.status)}`}>
          {statusLabel}
        </dd>
        {dispute.outcome && (
          <>
            <dt className="text-sm text-ink-muted">Outcome</dt>
            <dd className="text-sm">{dispute.outcome.replace(/_/g, ' ')}</dd>
          </>
        )}
      </dl>

      <div className="space-y-3">
        <p className="text-sm font-semibold">Reason for the dispute</p>
        <p className="rounded-md border border-line bg-surface p-3 text-sm leading-6">
          {dispute.reason}
        </p>
      </div>

      <div className="space-y-2">
        <p className="text-sm font-semibold">Agreed scope</p>
        {included.length === 0 && excluded.length === 0 ? (
          <p className="text-sm text-ink-muted">
            Scope details weren't itemized on this quote.
          </p>
        ) : (
          <div className="space-y-3 rounded-md border border-line bg-surface p-3">
            {included.length > 0 && <ScopeReadList title="Included" items={included} included />}
            {excluded.length > 0 && <ScopeReadList title="Not included" items={excluded} />}
          </div>
        )}
      </div>

      {dispute.resolutionNote && (
        <div className="space-y-3">
          <p className="text-sm font-semibold">Resolution note</p>
          <p className="rounded-md border border-line bg-surface p-3 text-sm leading-6">
            {dispute.resolutionNote}
          </p>
          {dispute.resolvedBy && (
            <p className="text-xs text-ink-muted">
              Resolved by {dispute.resolvedBy}{' '}
              {dispute.resolvedAt ? '· ' + formatDateTime(dispute.resolvedAt) : ''}
            </p>
          )}
        </div>
      )}

      {photos.length > 0 && (
        <div className="space-y-3">
          <p className="text-sm font-semibold">Job photos</p>
          <div className="grid grid-cols-4 gap-2">
            {photos.map((photo) => (
              <button
                key={photo.id}
                type="button"
                onClick={() => setPhotoPreview(photo)}
                aria-label={`Enlarge ${photo.kind}`}
                className="block w-full rounded-md"
              >
                <AuthImage
                  url={photo.url}
                  alt={photo.kind}
                  className="aspect-square w-full rounded-md border border-line object-cover"
                />
              </button>
            ))}
          </div>
          <Sheet open={Boolean(photoPreview)} onClose={() => setPhotoPreview(null)} title="Photo">
            {photoPreview && (
              <div className="space-y-3">
                <AuthImage
                  url={photoPreview.url}
                  alt={photoPreview.kind}
                  className="w-full rounded-md border border-line"
                />
                <p className="text-sm text-ink-muted">{photoPreview.kind}</p>
              </div>
            )}
          </Sheet>
        </div>
      )}

      {messages.length > 0 && (
        <div className="space-y-3">
          <p className="text-sm font-semibold">Message thread</p>
          <div className="space-y-2 max-h-[300px] overflow-y-auto border border-line rounded-md p-3 bg-surface">
            {messages.map((m) => (
              <div
                key={m.id}
                className={`flex flex-col gap-1 ${
                  m.senderIsMe ? 'items-end' : 'items-start'
                }`}
              >
                <p className={`text-sm rounded-md p-2 max-w-[80%] break-words ${
                  m.senderIsMe ? 'bg-accent text-white' : 'bg-canvas border border-line text-ink'
                }`}>
                  {m.body ?? 'Photo'}
                </p>
                <p className="text-[10px] text-ink-muted">{formatDateTime(m.createdAt)}</p>
              </div>
            ))}
          </div>
        </div>
      )}

      {dispute.status === 'RESOLVED' ? (
        <div className="space-y-2">
          <p className="text-sm text-ink-muted">
            This dispute is resolved. Outcome:{' '}
            <span className="font-semibold">{dispute.outcome.replace(/_/g, ' ')}</span>.
          </p>
        </div>
      ) : (
        <form onSubmit={(e) => { e.preventDefault(); onResolve() }} className="space-y-3">
          <div className="space-y-2">
            <p className="text-sm font-semibold">Outcome</p>
            <Select value={outcome ?? ''} onChange={(e) => setOutcome(e.target.value)}>
              <option value="">Choose an outcome</option>
              {OUTCOMES.map((o) => (
                <option key={o.value} value={o.value}>{o.label}</option>
              ))}
            </Select>
          </div>
          <Field label="Resolution note">
            <Textarea
              value={note}
              onChange={(e) => setNote(e.target.value)}
              rows={3}
              placeholder="e.g. The work was completed to an acceptable standard. Release payment to the tradesperson."
              required
            />
          </Field>
          {error && <Alert>{error}</Alert>}
          <Button
            type="submit"
            variant="primary"
            className="w-full"
            aria-busy={busy}
            disabled={busy || !outcome || !note.trim()}
          >
            {busy ? 'Resolving...' : 'Resolve dispute'}
          </Button>
          <Button
            type="button"
            variant="secondary"
            className="w-full sm:w-auto"
            onClick={onReview}
            disabled={busy || dispute.status === 'UNDER_REVIEW'}
          >
            {dispute.status === 'UNDER_REVIEW'
              ? 'Already under review'
              : busy
                ? 'Saving...'
                : 'Mark under review'}
          </Button>
        </form>
      )}
    </div>
  )
}

function ScopeReadList({ title, items, included = false }) {
  const Icon = included ? Check : Minus
  return (
    <div className="space-y-1">
      <p className="text-[11px] font-semibold uppercase tracking-[0.08em] text-ink-muted">
        {title}
      </p>
      <ul className="space-y-1">
        {items.map((item, index) => (
          <li key={`${item}-${index}`} className="flex items-start gap-2 text-sm leading-6">
            <Icon
              className={`mt-1 size-4 shrink-0 ${included ? 'text-accent' : 'text-ink-muted'}`}
              aria-hidden="true"
            />
            <span className="min-w-0 break-words">{item}</span>
          </li>
        ))}
      </ul>
    </div>
  )
}

function disputeStatusClass(status) {
  return {
    OPEN: 'bg-accent text-ink',
    UNDER_REVIEW: 'bg-accent text-ink',
    RESOLVED: 'bg-signal-soft text-green-800 border border-signal/25',
  }[status] || 'bg-canvas text-ink-muted'
}
