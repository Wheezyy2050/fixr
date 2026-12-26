import { useEffect, useState } from 'react'
import {
  Check,
  CheckCircle2,
  ChevronRight,
  Copy,
  FileText,
  KeyRound,
  Minus,
  Printer,
  RotateCcw,
  MessageSquare,
} from 'lucide-react'
import { tradeLabel, tradesLabel } from './constants'
import { api, apiUrl } from './api'
import { bookingPriceText, buildWhatsAppUrl, supportWhatsappNumber } from './whatsapp'
import {
  CUSTOMER_BOOKING_STATUS,
  JOB_STATUS,
  distanceText,
  formatCurrency,
  formatDate,
  sentenceCase,
  titleCase,
} from './format'
import { JobPhotoSection } from './photos'
import { DurationPill, ScopeSummary } from './ScopeDetails'
import { durationLabel } from './scope'
import Sheet from './sheet'
import { Alert, Button, Field, Input, Select, Textarea } from './ui'

function ReceiptRow({ label, value, strong = false }) {
  return (
    <div
      className={`flex items-baseline justify-between gap-3 py-1.5 ${
        strong ? 'border-t border-line pt-2 font-semibold' : ''
      }`}
    >
      <dt className={`shrink-0 ${strong ? '' : 'text-ink-muted'}`}>{label}</dt>
      <dd className="min-w-0 break-words text-right tabular-nums">{value}</dd>
    </div>
  )
}

/* A receipt for one booking, built only from the job and its booking. */
function JobReceipt({ job, request, dispute, onTrack }) {
  const [statusLabel] = JOB_STATUS[job.status] ?? [job.status]
  const completedAt = (job.statusHistory ?? [])
    .filter((entry) => entry.status === 'COMPLETED')
    .at(-1)?.changedAt
  const hasQuote =
    request && (request.callOutFee != null || request.labor != null || request.parts != null)
  const total =
    Number(request?.callOutFee ?? 0) + Number(request?.labor ?? 0) + Number(request?.parts ?? 0)
  const included = request?.includedItems ?? []
  const excluded = request?.excludedItems ?? []
  const duration = durationLabel(request?.estimatedDurationMinutes)

  return (
    <div className="receipt-print space-y-4 text-sm">
      <header className="flex items-start justify-between gap-3 border-b border-line pb-3">
        <div>
          <p className="text-xl font-bold tracking-[-0.03em]">Fixr</p>
          <p className="text-ink-muted">Skilled local pros</p>
        </div>
        <div className="text-right">
          <p className="text-[10px] font-bold uppercase tracking-[0.18em] text-ink-muted">
            Booking receipt
          </p>
          <p className="font-semibold tabular-nums">#{job.id}</p>
        </div>
      </header>

      <div className="flex items-start gap-3 rounded-md border border-line bg-surface-soft p-3">
        <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-accent" aria-hidden="true" />
        <div className="min-w-0 space-y-0.5">
          <p className="font-semibold">
            {job.status === 'COMPLETED' ? 'Job completed' : 'Booking confirmed'}
          </p>
          <p className="text-ink-muted">
            {sentenceCase(job.title)} &middot; {tradeLabel(job.trade)}
          </p>
        </div>
      </div>

      <dl className="space-y-1">
        <ReceiptRow label="Service" value={sentenceCase(job.title)} />
        <ReceiptRow label="Trade" value={tradeLabel(job.trade)} />
        <ReceiptRow label="Provider" value={request?.providerName ?? '\u2014'} />
        <ReceiptRow label="Customer" value={request?.customerName ?? '\u2014'} />
        <ReceiptRow label="Suburb" value={titleCase(job.area)} />
        <ReceiptRow
          label="Address"
          value={job.streetAddress || 'Shared with your tradesperson'}
        />
        <ReceiptRow label="Schedule" value={formatDate(job.createdAt)} />
        {request?.eta && <ReceiptRow label="ETA" value={request.eta} />}
        <ReceiptRow label="Rough duration" value={duration || 'Not specified'} />
        <ReceiptRow label="Status" value={statusLabel} />
        <ReceiptRow label="Completed" value={completedAt ? formatDate(completedAt) : '\u2014'} />
        {request?.providerTrades?.length > 0 && (
          <ReceiptRow label="Trades" value={tradesLabel({ trades: request.providerTrades })} />
        )}
        {dispute?.resolutionNote && (
          <ReceiptRow
            label="Dispute resolution"
            value={`${dispute.outcome?.replace(/_/g, ' ')} \u2014 ${dispute.resolutionNote}`}
          />
        )}
      </dl>

      <section className="space-y-2">
        <h3 className="font-semibold">Agreed scope</h3>
        {included.length === 0 && excluded.length === 0 ? (
          <p className="text-ink-muted">Scope details weren't itemized on this quote.</p>
        ) : (
          <div className="space-y-2">
            {included.length > 0 && <ScopeList title="Included" items={included} included />}
            {excluded.length > 0 && <ScopeList title="Not included" items={excluded} />}
          </div>
        )}
      </section>

      <section className="space-y-1">
        <h3 className="font-semibold">Quote and final price</h3>
        {hasQuote && (
          <dl>
            <ReceiptRow
              label="Call-out"
              value={request.callOutFee != null ? formatCurrency(request.callOutFee) : '\u2014'}
            />
            <ReceiptRow
              label="Labor"
              value={request.labor != null ? formatCurrency(request.labor) : '\u2014'}
            />
            <ReceiptRow
              label="Parts"
              value={request.parts != null ? formatCurrency(request.parts) : '\u2014'}
            />
            <ReceiptRow label="Quoted total" value={formatCurrency(total)} strong />
          </dl>
        )}
        {request?.agreedPrice != null ? (
          <dl>
            <ReceiptRow
              label={job.status === 'COMPLETED' ? 'Final price' : 'Agreed price'}
              value={formatCurrency(request.agreedPrice)}
              strong
            />
            {request.agreedPriceNote && <ReceiptRow label="Price note" value={request.agreedPriceNote} />}
          </dl>
        ) : !hasQuote ? (
          <p className="text-ink-muted">No quote or agreed price recorded.</p>
        ) : null}
      </section>

      {request?.completionPin && (
        <CompletionPin
          pin={request.completionPin}
          providerName={request?.providerName ?? 'your tradesperson'}
        />
      )}

      <JobPhotoSection jobId={job.id} kinds={['ISSUE']} heading="Problem photos" />

      <div className="no-print space-y-2 pt-2">
        {onTrack && (
          <Button onClick={onTrack} className="w-full">
            <ChevronRight className="size-5" aria-hidden="true" />
            Track job
          </Button>
        )}
        <Button variant="secondary" onClick={() => window.print()} className="w-full">
          <Printer className="size-5" aria-hidden="true" />
          Print / Download PDF receipt
        </Button>
        <p className="text-ink-muted">
          In the print dialog, choose &ldquo;Save as PDF&rdquo; to keep a copy.
        </p>
      </div>
    </div>
  )
}

/* Both scope lists print in full, so the receipt never hides an exclusion. */
function ScopeList({ title, items, included = false }) {
  const Icon = included ? Check : Minus
  return (
    <div className="space-y-1">
      <p className="text-[11px] font-semibold uppercase tracking-[0.08em] text-ink-muted">
        {title}
      </p>
      <ul className="space-y-1">
        {items.map((item, index) => (
          <li key={`${item}-${index}`} className="flex items-start gap-2">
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

/* The PIN the customer shares with the tradesperson once the work is done. */
function CompletionPin({ pin, providerName }) {
  const [state, setState] = useState('idle')

  async function copy() {
    try {
      await navigator.clipboard.writeText(pin)
      setState('copied')
    } catch {
      setState('error')
    }
  }

  return (
    <div className="mt-2 space-y-2 rounded-md border border-line bg-surface-soft p-3">
      <p className="flex flex-wrap items-center gap-2 text-sm font-semibold">
        <KeyRound className="size-4 shrink-0" aria-hidden="true" />
        Completion PIN:
        <span className="rounded-sm bg-surface px-2 py-0.5 font-mono tracking-[0.2em] ring-1 ring-inset ring-control">
          {pin}
        </span>
      </p>
      <p className="text-sm text-ink-muted">
        Share this with {providerName} only when the job is done. They enter it to close the job.
      </p>
      <Button variant="secondary" onClick={copy} className="no-print">
        {state === 'copied' ? (
          <Check className="size-5" aria-hidden="true" />
        ) : (
          <Copy className="size-5" aria-hidden="true" />
        )}
        {state === 'copied' ? 'Copied' : 'Copy PIN'}
      </Button>
      {state === 'error' && (
        <p className="text-sm text-red-700">Couldn't copy. Type the PIN from above.</p>
      )}
      <span className="sr-only" role="status">
        {state === 'copied' ? 'PIN copied' : ''}
      </span>
    </div>
  )
}

/*
 * Two-way decision on the provider-set price. Legacy priced rows have no
 * stored status yet, so they read as awaiting a decision (the backend
 * accepts a response from that state too). Completed/cancelled jobs are
 * locked with no actions.
 */
function PriceApprovalPanel({ request, job, onChanged }) {
  const [declining, setDeclining] = useState(false)
  const [reason, setReason] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const amount = formatCurrency(request.agreedPrice)
  const status = request.agreedPriceStatus ?? 'PENDING'
  const locked =
    job.status === 'COMPLETED' ||
    job.status === 'CANCELLED' ||
    ['CANCELLED', 'DECLINED', 'DISPUTED'].includes(request.status)

  async function act(path, body) {
    if (busy) return
    setBusy(true)
    setError('')
    try {
      await api(`/bookings/${request.id}/${path}`, { method: 'POST', body })
      if (onChanged) {
        await onChanged()
      } else {
        window.location.reload()
      }
    } catch {
      setError("We couldn't save your response. Try again.")
    } finally {
      setBusy(false)
    }
  }

  if (status === 'APPROVED') {
    return (
      <p className="mt-1">
        <span className="inline-flex rounded-full bg-accent px-2.5 py-1 text-xs font-semibold text-white">
          Price agreed · {amount}
        </span>
      </p>
    )
  }

  if (status === 'DECLINED') {
    return (
      <div className="mt-2 space-y-1 rounded-md border border-line bg-surface-soft p-3">
        <p>
          <span className="inline-flex rounded-full bg-surface px-2.5 py-1 text-xs font-semibold text-ink-muted ring-1 ring-line">
            Price declined
          </span>{' '}
          <span className="text-sm font-semibold tabular-nums">{amount}</span>
        </p>
        {request.priceDeclineReason && (
          <p className="text-sm text-ink-muted">Your reason: {request.priceDeclineReason}</p>
        )}
        <p className="text-sm text-ink-muted">
          Waiting for {request.providerName || 'your provider'} to send an updated quote.
        </p>
      </div>
    )
  }

  if (locked) {
    return (
      <p className="mt-1 text-sm font-semibold tabular-nums">
        {job.status === 'COMPLETED' ? 'Final price: ' : 'Agreed price: '}
        {amount}
      </p>
    )
  }

  return (
    <section
      aria-label="Price approval"
      className="mt-2 space-y-3 rounded-md border border-accent/40 bg-accent-soft p-3"
    >
      <div className="flex flex-wrap items-center gap-2">
        <p className="text-base font-bold tabular-nums">Quote: {amount}</p>
        <span className="inline-flex rounded-full bg-surface px-2.5 py-1 text-xs font-semibold text-accent ring-1 ring-accent/30">
          Waiting for your approval
        </span>
      </div>
      {request.agreedPriceNote && (
        <p className="text-sm text-ink-muted">{request.agreedPriceNote}</p>
      )}
      <p className="text-sm text-ink-muted">
        Only share your Completion PIN once the work is done.
      </p>
      {declining ? (
        <form
          className="space-y-3"
          onSubmit={(e) => {
            e.preventDefault()
            act('price/decline', { reason: reason.trim() || null })
          }}
        >
          <Field label="Reason (optional)">
            <Input
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              maxLength={300}
              placeholder="e.g. That is more than I budgeted"
            />
          </Field>
          {error && <Alert>{error}</Alert>}
          <div className="grid gap-2 sm:grid-cols-2">
            <Button type="submit" variant="outline" aria-busy={busy}>
              {busy ? 'Sending…' : 'Send decline'}
            </Button>
            <Button
              type="button"
              variant="secondary"
              disabled={busy}
              onClick={() => setDeclining(false)}
            >
              Cancel
            </Button>
          </div>
        </form>
      ) : (
        <div className="grid gap-2 sm:grid-cols-2">
          <Button
            variant="accent"
            aria-busy={busy}
            disabled={busy}
            onClick={() => act('price/approve')}
          >
            Agree to {amount}
          </Button>
          <Button
            variant="outline"
            disabled={busy}
            onClick={() => {
              setError('')
              setDeclining(true)
            }}
          >
            Decline
          </Button>
        </div>
      )}
      {!declining && error && <Alert>{error}</Alert>}
    </section>
  )
}

const PROGRESS_STEPS = ['Posted', 'Quoted', 'Booked', 'On the way', 'In progress', 'Done']

/* Once the parent job is closed, an accepted booking should not read as active. */
const CLOSED_JOB_LABEL = {
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
  DISPUTED: 'Disputed',
}
const CLOSED_JOB_NOTE = {
  COMPLETED: 'This job is finished.',
  CANCELLED: 'This job was cancelled.',
  DISPUTED: 'This job is disputed.',
}

/* The address is only hidden while nobody has taken the job. */
const ADDRESS_NOTE = {
  OPEN: 'Hidden from providers until one accepts your job.',
  QUOTED: 'Hidden from providers until one accepts your job.',
  BOOKED: 'Shared with your tradesperson.',
  ON_THE_WAY: 'Shared with your tradesperson.',
  IN_PROGRESS: 'Shared with your tradesperson.',
  COMPLETED: 'Shared with your tradesperson.',
}

function getProgressStep(job, requests) {
  if (job.status === 'COMPLETED') return 6
  if (job.status === 'IN_PROGRESS') return 4
  if (job.status === 'ON_THE_WAY') return 3
  if (job.status === 'BOOKED') return 2
  if (job.status === 'QUOTED' || requests.some((request) => request.status === 'QUOTED')) return 1
  return 0
}

function JobProgress({ activeStep }) {
  return (
    <ol aria-label="Job progress" className="flex px-4 pb-4 md:px-6 md:pb-6">
      {PROGRESS_STEPS.map((label, index) => {
        const complete = index < activeStep
        const current = index === activeStep

        return (
          <li
            key={label}
            aria-current={current ? 'step' : undefined}
            className={`relative flex min-w-0 flex-1 flex-col items-center gap-1.5 text-center after:absolute after:left-[calc(50%+0.625rem)] after:right-[calc(-50%+0.625rem)] after:top-2.5 after:h-px after:content-[''] ${
              index === PROGRESS_STEPS.length - 1
                ? 'after:hidden'
                : complete
                  ? 'after:bg-accent'
                  : 'after:bg-line'
            }`}
          >
            <span
              aria-hidden="true"
              className={`z-10 flex size-5 items-center justify-center rounded-full border text-[10px] ${
                complete || current
                  ? 'border-accent bg-accent text-white'
                  : 'border-control bg-surface text-ink-muted'
              }`}
            >
              {complete ? <Check className="size-3" /> : index + 1}
            </span>
            <span className={`text-xs ${current ? 'font-semibold text-accent' : 'text-ink-muted'}`}>
              {label}
            </span>
          </li>
        )
      })}
    </ol>
  )
}

export default function JobCard({
  job,
  requests = [],
  conversations = [],
  onOpenChat,
  onOpenProvider,
  onBookAgain,
  onRateJob,
  onChanged,
  highlighted = false,
  previous = false,
}) {
  const [open, setOpen] = useState(highlighted)
  const [wasHighlighted, setWasHighlighted] = useState(highlighted)
  /* A notification arriving for a mounted card opens it (render-phase adjust). */
  if (highlighted !== wasHighlighted) {
    setWasHighlighted(highlighted)
    if (highlighted) setOpen(true)
  }
  const [receiptOpen, setReceiptOpen] = useState(false)
  const [actionError, setActionError] = useState('')
  const [cancelReason, setCancelReason] = useState('')
  const [cancelConfirmId, setCancelConfirmId] = useState(null)
  const [rescheduleDeclineId, setRescheduleDeclineId] = useState(null)
  const [rescheduleDeclineReason, setRescheduleDeclineReason] = useState('')
  const [actionBusyId, setActionBusyId] = useState(null)
  const [disputeOpen, setDisputeOpen] = useState(false)
  const [status, detail] = JOB_STATUS[job.status] ?? [job.status, '']
  const acceptedRequest = requests.find((r) => r.status === 'ACCEPTED') ?? requests[0]
  const [dispute, setDispute] = useState(null)

  useEffect(() => {
    let cancelled = false
    if (acceptedRequest?.status === 'DISPUTED') {
      api(`/bookings/${acceptedRequest.id}/dispute`)
        .then((d) => {
          if (!cancelled) setDispute(d)
        })
        .catch(() => null)
    }
    return () => {
      cancelled = true
    }
  }, [acceptedRequest])

  /* A notification for this job scrolls its (now open) card into view. */
  useEffect(() => {
    if (!highlighted) return
    requestAnimationFrame(() => {
      document.getElementById(`job-${job.id}`)?.scrollIntoView({ block: 'start' })
    })
  }, [highlighted, job.id])

  async function cancelBooking(id) {
    setActionError('')
    setActionBusyId(id)
    try {
      const qs = cancelReason ? `?reason=${encodeURIComponent(cancelReason)}` : ''
      await api(`/bookings/${id}/cancel${qs}`, { method: 'PATCH' })
      setCancelConfirmId(null)
      window.location.reload()
    } catch (err) {
      setActionError(err.status === 409 ? err.message : "We couldn't cancel this booking. Try again.")
    } finally {
      setActionBusyId(null)
    }
  }

  async function decideReschedule(id, approve) {
    setActionError('')
    setActionBusyId(id)
    try {
      if (approve) {
        await api(`/bookings/${id}/reschedule/approve`, { method: 'POST' })
      } else {
        await api(`/bookings/${id}/reschedule/decline`, {
          method: 'POST',
          body: { reason: rescheduleDeclineReason.trim() || null },
        })
      }
      setRescheduleDeclineId(null)
      setRescheduleDeclineReason('')
      window.location.reload()
    } catch (err) {
      setActionError(
        err.status === 409 || err.status === 400
          ? err.message
          : "We couldn't update the reschedule request. Try again."
      )
    } finally {
      setActionBusyId(null)
    }
  }

  async function reopenBooking(id) {
    setActionError('')
    try {
      await api(`/bookings/${id}/reopen`, { method: 'PATCH' })
      window.location.reload()
    } catch {
      setActionError("We couldn't reopen this booking. Try again.")
    }
  }

  const unreadFor = (providerId) =>
    conversations.find((c) => c.providerId === providerId)?.unreadCount ?? 0
  const hasChat = (providerId) => conversations.some((c) => c.providerId === providerId)
  const totalUnread = conversations.reduce((sum, c) => sum + c.unreadCount, 0)
  /* The receipt is also the booking confirmation: available once a pro is on it. */
  const receiptRequest =
    requests.find((r) => ['ACCEPTED', 'DISPUTED'].includes(r.status)) ??
    (job.status === 'COMPLETED' ? acceptedRequest : null)

  function trackJob() {
    setReceiptOpen(false)
    setOpen(true)
    requestAnimationFrame(() => {
      document.getElementById(`job-${job.id}`)?.scrollIntoView({ block: 'start' })
    })
  }

  return (
    <li id={`job-${job.id}`} className="overflow-hidden rounded-md border border-line bg-surface">
      <h3>
        <button
          type="button"
          aria-expanded={open}
          onClick={() => setOpen(!open)}
          className="flex min-h-12 w-full items-start gap-3 p-4 text-left md:p-6"
        >
          <span className="min-w-0 flex-1 space-y-1">
            <span className="flex min-w-0 flex-wrap items-center gap-2 text-base font-semibold">
              <span className="min-w-0">{sentenceCase(job.title)}</span>
              <DurationPill minutes={acceptedRequest?.estimatedDurationMinutes} />
            </span>
            <span className="block text-sm">
              <span className="font-semibold">{status}</span>
              <span className="text-ink-muted"> &middot; {detail}</span>
            </span>
            <span className="block text-sm text-ink-muted">
              {tradeLabel(job.trade)} &middot; {titleCase(job.area)} &middot;{' '}
              {formatDate(job.createdAt)}
            </span>
            {previous && (
              <span className="block break-words text-sm text-ink-muted">
                {acceptedRequest?.providerName ?? 'No provider'} · Final price:{' '}
                {acceptedRequest?.agreedPrice != null
                  ? formatCurrency(acceptedRequest.agreedPrice)
                  : 'Not set'}
                {acceptedRequest && (
                  <> · {acceptedRequest.reviewed && acceptedRequest.reviewRating != null
                    ? `Rated ${acceptedRequest.reviewRating}★`
                    : 'Rate now'}</>
                )}
              </span>
            )}
            {totalUnread > 0 && (
              <span className="block text-sm font-semibold">
                {totalUnread} new {totalUnread === 1 ? 'message' : 'messages'}
              </span>
            )}
            <span
              className={`block text-sm font-normal leading-6 ${open ? '' : 'line-clamp-2'}`}
            >
              {job.description}
            </span>
          </span>
          <ChevronRight
            className={`mt-0.5 size-5 shrink-0 text-ink-muted transition-transform duration-150 ${
              open ? 'rotate-90' : ''
            }`}
            aria-hidden="true"
          />
        </button>
      </h3>

      {job.status !== 'CANCELLED' && (
        <JobProgress activeStep={getProgressStep(job, requests)} />
      )}

      {receiptRequest && (
        <div className="grid gap-2 border-t border-line px-4 py-3 sm:grid-cols-2 md:px-6 sm:justify-items-start">
          <Button variant="secondary" onClick={() => setReceiptOpen(true)}>
            <FileText className="size-5" aria-hidden="true" />
            View receipt
          </Button>
          {job.status === 'COMPLETED' && onBookAgain && (
            <Button
              variant="outline"
              onClick={() => onBookAgain({ trade: job.trade, area: job.area })}
            >
              <RotateCcw className="size-5" aria-hidden="true" />
              Book again
            </Button>
          )}
          {previous && acceptedRequest && (
            <div className="col-span-full flex min-w-0 flex-wrap gap-2">
              {job.status === 'COMPLETED' && !acceptedRequest.reviewed && (
                <Button onClick={() => onRateJob?.(acceptedRequest)}>Rate now</Button>
              )}
              <Button
                variant="secondary"
                onClick={() => onOpenChat(job.id, acceptedRequest.providerId)}
              >
                <MessageSquare className="size-5" aria-hidden="true" />
                Message
              </Button>
              {acceptedRequest.providerHasWhatsapp && acceptedRequest.providerWhatsAppNumber && (
                <a
                  href={buildWhatsAppUrl(
                    acceptedRequest.providerWhatsAppNumber,
                    `Fixr job\n${sentenceCase(job.title)}\nBooking #${acceptedRequest.id}`
                  )}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex min-h-12 items-center justify-center rounded-md border border-control bg-surface px-4 text-sm font-medium text-ink transition-colors hover:bg-canvas"
                >
                  Chat on WhatsApp
                </a>
              )}
              <Button variant="outline" onClick={() => setDisputeOpen(true)}>
                <MessageSquare className="size-5" aria-hidden="true" />
                Report an issue on WhatsApp
              </Button>
            </div>
          )}
        </div>
      )}

      {open && (
        <div className="space-y-4 px-4 pb-4 md:px-6 md:pb-6">
          {job.streetAddress && (
            <p className="text-sm">
              <span className="font-semibold">Your address:</span> {job.streetAddress}
              {ADDRESS_NOTE[job.status] && (
                <span className="block text-ink-muted">{ADDRESS_NOTE[job.status]}</span>
              )}
            </p>
          )}

          {job.photoUrls?.length > 0 && (
            <div className="grid grid-cols-4 gap-2">
              {job.photoUrls.map((url) => (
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

          <JobPhotoSection jobId={job.id} />

          <div className="space-y-3">
            <h4 className="text-sm font-semibold">Tradespeople you asked</h4>
            {requests.length === 0 ? (
              <p className="text-sm text-ink-muted">
                No one yet. Open the Find tab to ask a tradesperson.
              </p>
            ) : (
              <ul className="space-y-3">
                {requests.map((r) => {
                  const [label, text] = CUSTOMER_BOOKING_STATUS[r.status] ?? [r.status, '']
                  const unread = unreadFor(r.providerId)
                  const showChat = r.status !== 'DECLINED' || hasChat(r.providerId)
                  const closedLabel = CLOSED_JOB_LABEL[job.status]
                  const closedNote = CLOSED_JOB_NOTE[job.status]
                  const rowActive = ['PENDING', 'QUOTED', 'ACCEPTED'].includes(r.status)
                  const rowLabel = closedLabel && rowActive ? closedLabel : label
                  const rowText = closedNote && rowActive ? closedNote : text
                  const hasQuoteAmounts =
                    r.callOutFee != null || r.labor != null || r.parts != null
                  const quoteParts = [
                    r.callOutFee != null
                      ? `Call-out R${Number(r.callOutFee).toLocaleString('en-ZA')}`
                      : null,
                    r.labor != null ? `Labor R${Number(r.labor).toLocaleString('en-ZA')}` : null,
                    r.parts != null ? `Parts R${Number(r.parts).toLocaleString('en-ZA')}` : null,
                  ].filter(Boolean)
                  const quoteTotal =
                    Number(r.callOutFee ?? 0) + Number(r.labor ?? 0) + Number(r.parts ?? 0)
                  const displayedAgreedPrice =
                    r.agreedPrice ?? (r.status === 'ACCEPTED' && hasQuoteAmounts ? quoteTotal : null)
                  return (
                    <li
                      key={r.id}
                      className="space-y-3"
                    >
                      <div className="min-w-0 space-y-0.5">
                        <p className="font-semibold">{r.providerName}</p>
                        {r.providerTrades?.length > 0 && (
                          <p className="text-sm text-ink-muted">
                            {tradesLabel({ trades: r.providerTrades })}
                          </p>
                        )}
                        <p className="text-sm">
                          <span className="font-semibold">{rowLabel}</span>
                          <span className="text-ink-muted"> &middot; {rowText}</span>
                        </p>
                        <button
                          type="button"
                          onClick={() => onOpenProvider?.(r.providerId)}
                          className="inline-flex min-h-12 items-center gap-1 text-sm font-medium text-accent transition-colors duration-150 hover:underline"
                        >
                          View profile
                          <ChevronRight className="size-4" aria-hidden="true" />
                        </button>
                        {typeof r.distanceKm === 'number' && (
                          <p className="text-sm text-ink-muted">{distanceText(r.distanceKm)}</p>
                        )}
                        {r.agreedPrice != null ? (
                          <PriceApprovalPanel request={r} job={job} onChanged={onChanged} />
                        ) : displayedAgreedPrice != null ? (
                          <div className="mt-1 space-y-0.5">
                            <p className="text-sm font-semibold tabular-nums">
                              {job.status === 'COMPLETED' ? 'Final price: ' : 'Agreed price: '}
                              {formatCurrency(displayedAgreedPrice)}
                            </p>
                          </div>
                        ) : !hasQuoteAmounts && !['DECLINED', 'CANCELLED', 'DISPUTED'].includes(r.status) ? (
                          <p className="mt-1 text-sm text-ink-muted">To be quoted after reviewing details</p>
                        ) : null}
                        {hasQuoteAmounts ? (
                          <div className="mt-2 space-y-2 rounded-md border border-line p-3">
                            <p className="flex flex-wrap items-center gap-2 text-sm font-semibold">
                              {r.status === 'ACCEPTED' ? 'Agreed quote' : 'Quote'}:
                              <span className="tabular-nums">
                                R{quoteTotal.toLocaleString('en-ZA')}
                              </span>
                              <DurationPill minutes={r.estimatedDurationMinutes} />
                            </p>
                            <p className="text-sm text-ink-muted">{quoteParts.join(' \u00b7 ')}</p>
                            {r.eta && <p className="text-sm text-ink-muted">ETA: {r.eta}</p>}
                            <ScopeSummary
                              included={r.includedItems ?? []}
                              excluded={r.excludedItems ?? []}
                            />
                          </div>
                        ) : r.eta ? (
                          <p className="mt-2 text-sm text-ink-muted">ETA: {r.eta}</p>
                        ) : null}
                        {r.completionPin &&
                          r.status === 'ACCEPTED' &&
                          !['COMPLETED', 'CANCELLED', 'DISPUTED'].includes(job.status) && (
                            <CompletionPin pin={r.completionPin} providerName={r.providerName} />
                          )}
                        {r.completionPhotoUrls?.length > 0 && (
                          <div className="mt-2 space-y-1">
                            <p className="text-sm font-semibold">Completion photos</p>
                            <div className="grid grid-cols-4 gap-2">
                              {r.completionPhotoUrls.map((url) => (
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
                      </div>
                      <div className="flex w-full flex-wrap items-start gap-2">
                        {job.status === 'COMPLETED' && r.status === 'ACCEPTED' && !r.reviewed && (
                          <Button
                            variant="outline"
                            className="shrink-0"
                            aria-label={`Rate ${r.providerName}`}
                            onClick={() => onRateJob?.(r)}
                          >
                            Review
                          </Button>
                        )}
                        {r.status === 'QUOTED' && (
                          <>
                            <Button
                              className="shrink-0"
                              onClick={async () => {
                                setActionError('')
                                try {
                                  await api(`/bookings/${r.id}/accept-quote`, { method: 'PATCH' })
                                  window.location.reload()
                                } catch {
                                  setActionError("We couldn't accept this quote. Try again.")
                                }
                              }}
                            >
                              Accept
                            </Button>
                            <Button
                              variant="secondary"
                              className="shrink-0"
                              onClick={async () => {
                                setActionError('')
                                try {
                                  await api(`/bookings/${r.id}/decline-quote`, { method: 'PATCH' })
                                  window.location.reload()
                                } catch {
                                  setActionError("We couldn't decline this quote. Try again.")
                                }
                              }}
                            >
                              Decline
                            </Button>
                          </>
                        )}
                        {showChat && (
                          <Button
                            variant="secondary"
                            className="shrink-0"
                            aria-label={`Message ${r.providerName}`}
                            onClick={() => onOpenChat(job.id, r.providerId)}
                          >
                            Message{unread > 0 ? ` (${unread} new)` : ''}
                          </Button>
                        )}
                        {['PENDING', 'QUOTED', 'ACCEPTED'].includes(r.status) && (
                          <div className="w-full space-y-2 border-t border-line pt-3">
                            {r.providerHasWhatsapp && r.providerWhatsAppNumber ? (
                              <>
                                <p className="text-sm leading-5 text-ink-muted">
                                  You can chat with {r.providerName} on WhatsApp or use in-app chat to discuss details and payment.
                                </p>
                                <a
                                  href={buildWhatsAppUrl(
                                    r.providerWhatsAppNumber,
                                    `Fixr inquiry\nJob: ${sentenceCase(job.title)}\nTrade: ${tradeLabel(job.trade)}\nArea: ${titleCase(job.area)}\n${bookingPriceText(r)}\nBooking #${r.id}`
                                  )}
                                  target="_blank"
                                  rel="noopener noreferrer"
                                  className="inline-flex min-h-12 w-full items-center justify-center rounded-md border border-accent bg-accent px-4 text-base font-medium text-white"
                                >
                                  Chat on WhatsApp
                                </a>
                              </>
                            ) : (
                              <p className="text-sm leading-5 text-ink-muted">
                                You can chat with {r.providerName} in the app. They haven't added a WhatsApp number yet.
                              </p>
                            )}
                          </div>
                        )}
                        {['PENDING', 'QUOTED', 'ACCEPTED'].includes(r.status) &&
                          !['COMPLETED', 'CANCELLED', 'DISPUTED'].includes(job.status) &&
                          cancelConfirmId !== r.id && (
                          <Button
                            variant="outline"
                            className="shrink-0"
                            disabled={actionBusyId !== null}
                            onClick={() => {
                              setActionError('')
                              setCancelConfirmId(r.id)
                            }}
                          >
                            Cancel
                          </Button>
                        )}
                        {r.status === 'ACCEPTED' &&
                          !['CANCELLED', 'DISPUTED'].includes(job.status) && (
                            <Button
                              variant="secondary"
                              className="w-full sm:w-auto"
                              onClick={() => setDisputeOpen(true)}
                            >
                              <MessageSquare className="size-5" aria-hidden="true" />
                              Report an issue on WhatsApp
                            </Button>
                        )}
                        {r.status === 'DISPUTED' && (
                          <p className="rounded-md border border-line bg-surface-soft p-3 text-sm text-ink-muted">
                            This booking is closed. Use WhatsApp support for help.
                          </p>
                        )}
                      </div>
                      {r.status === 'CANCELLED' && r.cancelledBy && (
                        <p className="w-full text-xs text-ink-muted">
                          {r.cancelledBy === 'CUSTOMER'
                            ? 'Cancelled by you.'
                            : 'Cancelled by provider.'}
                        </p>
                      )}
                      {r.rescheduleStatus === 'PENDING' &&
                        !['COMPLETED', 'CANCELLED', 'DISPUTED'].includes(job.status) && (
                        <div className="w-full space-y-3 rounded-md border border-line bg-surface p-3">
                          <div className="space-y-1">
                            <h4 className="text-base font-semibold">Reschedule requested</h4>
                            <p className="text-sm text-ink-muted">
                              {r.providerName} asked to move this booking to{' '}
                              {r.rescheduleRequestedFor
                                ? new Date(r.rescheduleRequestedFor).toLocaleString('en-ZA', {
                                    dateStyle: 'medium',
                                    timeStyle: 'short',
                                  })
                                : 'a new time'}
                              .
                            </p>
                            {r.rescheduleNote && (
                              <p className="text-sm text-ink-muted">Note: {r.rescheduleNote}</p>
                            )}
                          </div>
                          {rescheduleDeclineId === r.id ? (
                            <div className="space-y-3">
                              <Field label="Reason (optional)">
                                <Textarea
                                  value={rescheduleDeclineReason}
                                  onChange={(e) => setRescheduleDeclineReason(e.target.value)}
                                  placeholder="e.g. I am not home at that time"
                                  maxLength={300}
                                  rows={2}
                                />
                              </Field>
                              <div className="grid gap-2 sm:grid-cols-2">
                                <Button
                                  variant="outline"
                                  onClick={() => {
                                    setRescheduleDeclineId(null)
                                    setRescheduleDeclineReason('')
                                  }}
                                >
                                  Keep pending
                                </Button>
                                <Button
                                  variant="danger"
                                  aria-busy={actionBusyId === r.id}
                                  disabled={actionBusyId !== null && actionBusyId !== r.id}
                                  onClick={() => decideReschedule(r.id, false)}
                                >
                                  Confirm decline
                                </Button>
                              </div>
                            </div>
                          ) : (
                            <div className="grid gap-2 sm:grid-cols-2">
                              <Button
                                aria-busy={actionBusyId === r.id}
                                disabled={actionBusyId !== null && actionBusyId !== r.id}
                                onClick={() => decideReschedule(r.id, true)}
                              >
                                Approve time
                              </Button>
                              <Button
                                variant="outline"
                                disabled={actionBusyId !== null}
                                onClick={() => {
                                  setActionError('')
                                  setRescheduleDeclineId(r.id)
                                }}
                              >
                                Decline
                              </Button>
                            </div>
                          )}
                        </div>
                      )}
                      {r.rescheduleStatus === 'APPROVED' && (
                        <p className="w-full text-xs text-ink-muted">
                          Reschedule confirmed
                          {r.rescheduleRequestedFor
                            ? ` for ${new Date(r.rescheduleRequestedFor).toLocaleString('en-ZA', {
                                dateStyle: 'medium',
                                timeStyle: 'short',
                              })}`
                            : ''}
                          .
                        </p>
                      )}
                      {r.rescheduleStatus === 'DECLINED' && (
                        <p className="w-full text-xs text-ink-muted">
                          Previous reschedule request declined.
                        </p>
                      )}
                      {cancelConfirmId === r.id && (
                        <div className="w-full space-y-3 rounded-md border border-line bg-surface p-3">
                          <h4 className="text-base font-semibold">Cancel this booking?</h4>
                          <p className="text-sm text-ink-muted">
                            {r.status === 'ACCEPTED'
                              ? 'The provider will be notified and this job will be cancelled.'
                              : 'The provider will be notified that you cancelled this request.'}
                          </p>
                          <Field label="Reason (optional)">
                            <Select value={cancelReason} onChange={(e) => setCancelReason(e.target.value)}>
                              <option value="">Choose a reason</option>
                              <option value="No longer needed">No longer needed</option>
                              <option value="Wrong trade">Wrong trade</option>
                              <option value="Scheduling changed">Scheduling changed</option>
                            </Select>
                          </Field>
                          <div className="grid gap-2 sm:grid-cols-2">
                            <Button
                              variant="outline"
                              onClick={() => setCancelConfirmId(null)}
                            >
                              Keep booking
                            </Button>
                            <Button
                              variant="danger"
                              aria-busy={actionBusyId === r.id}
                              disabled={actionBusyId !== null && actionBusyId !== r.id}
                              onClick={() => cancelBooking(r.id)}
                            >
                              Confirm cancel
                            </Button>
                          </div>
                        </div>
                      )}
                    </li>
                  )
                })}
              </ul>
            )}
          </div>
          {job.status === 'CANCELLED' && requests[0] && (
            <Button variant="secondary" onClick={() => reopenBooking(requests[0].id)}>
              Re-open
            </Button>
          )}
          {actionError && <Alert>{actionError}</Alert>}
        </div>
      )}

      <Sheet open={receiptOpen} onClose={() => setReceiptOpen(false)} title="Job receipt">
        <JobReceipt
          job={job}
          request={receiptRequest ?? acceptedRequest}
          dispute={dispute}
          onTrack={trackJob}
        />
      </Sheet>

      <Sheet
        open={disputeOpen}
        onClose={() => setDisputeOpen(false)}
        title="Report an issue on WhatsApp"
      >
        <div className="space-y-3">
          {supportWhatsappNumber() ? (
            <>
              <p className="text-sm leading-6 text-ink-muted">
                You can chat with Fixr support on WhatsApp about this job. Please attach any payment proof or screenshots.
              </p>
              <a
                href={buildWhatsAppUrl(supportWhatsappNumber(),
                  `Fixr support issue\nBooking #${acceptedRequest?.id ?? ''}\nTrade: ${tradeLabel(job.trade)}\nStatus: ${job.status}\nCustomer: ${acceptedRequest?.customerName ?? ''}\nProvider: ${acceptedRequest?.providerName ?? ''}`)}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex min-h-12 w-full items-center justify-center rounded-md border border-accent bg-accent px-4 text-base font-medium text-white"
              >
                Chat with support on WhatsApp
              </a>
            </>
          ) : (
            <Alert tone="info">
              WhatsApp support is not configured. Please keep your booking details, screenshots and payment proof for support.
            </Alert>
          )}
        </div>
      </Sheet>
    </li>
  )
}
