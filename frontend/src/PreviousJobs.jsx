import { useState } from 'react'
import { FileText, MessageSquare, Printer } from 'lucide-react'
import JobCard from './JobCard'
import { formatCurrency, formatDate, sentenceCase, titleCase } from './format'
import Sheet from './sheet'
import { buildWhatsAppUrl, supportWhatsappNumber } from './whatsapp'
import { Alert, Button, Card } from './ui'

const ACTIVE_JOB_STATUSES = ['OPEN', 'QUOTED', 'BOOKED', 'ON_THE_WAY', 'IN_PROGRESS']
const ACTIVE_BOOKING_STATUSES = ['PENDING', 'QUOTED', 'ACCEPTED']

export function CustomerPreviousJobs({ jobs, bookings, conversations, onOpenChat, onBookAgain, onRate, onChanged, focusedJobId }) {
  const previous = jobs.filter((job) => !ACTIVE_JOB_STATUSES.includes(job.status))
  if (previous.length === 0) {
    return <Card className="text-sm text-ink-muted">No previous jobs yet.</Card>
  }
  return (
    <ul className="space-y-3">
      {previous.map((job) => {
        const requests = bookings.filter((booking) => booking.jobId === job.id)
        return (
          <JobCard
            key={job.id}
            job={job}
            requests={requests}
            conversations={conversations.filter((conversation) => conversation.jobId === job.id)}
            onOpenChat={onOpenChat}
            onBookAgain={onBookAgain}
            onRateJob={onRate}
            onChanged={onChanged}
            highlighted={focusedJobId === job.id}
            previous
          />
        )
      })}
    </ul>
  )
}

function ProviderReceiptRow({ label, value, strong = false }) {
  return (
    <div className={`flex items-baseline justify-between gap-3 py-1.5 ${strong ? 'border-t border-line pt-2 font-semibold' : ''}`}>
      <dt className={strong ? '' : 'text-ink-muted'}>{label}</dt>
      <dd className="min-w-0 break-words text-right tabular-nums">{value}</dd>
    </div>
  )
}

function ProviderReceipt({ booking }) {
  const quoteTotal = Number(booking.callOutFee ?? 0) + Number(booking.labor ?? 0) + Number(booking.parts ?? 0)
  const hasQuote = booking.callOutFee != null || booking.labor != null || booking.parts != null
  const finalPrice = booking.agreedPrice ?? (hasQuote ? quoteTotal : null)
  return (
    <div className="receipt-print space-y-4 text-sm">
      <header className="flex items-start justify-between gap-3 border-b border-line pb-3">
        <div>
          <p className="text-xl font-bold tracking-[-0.03em]">Fixr</p>
          <p className="text-ink-muted">Skilled local pros</p>
        </div>
        <div className="text-right">
          <p className="text-[10px] font-bold uppercase tracking-[0.18em] text-ink-muted">Booking receipt</p>
          <p className="font-semibold tabular-nums">#{booking.id}</p>
        </div>
      </header>
      <dl>
        <ProviderReceiptRow label="Service" value={sentenceCase(booking.jobTitle)} />
        <ProviderReceiptRow label="Customer" value={booking.customerName || 'Customer'} />
        <ProviderReceiptRow label="Suburb" value={titleCase(booking.jobArea)} />
        <ProviderReceiptRow label="Date" value={formatDate(booking.jobUpdatedAt ?? booking.createdAt)} />
        <ProviderReceiptRow label="Status" value={booking.jobStatus} />
        {booking.callOutFee != null && <ProviderReceiptRow label="Call-out" value={formatCurrency(booking.callOutFee)} />}
        {booking.labor != null && <ProviderReceiptRow label="Labor" value={formatCurrency(booking.labor)} />}
        {booking.parts != null && <ProviderReceiptRow label="Parts" value={formatCurrency(booking.parts)} />}
        {hasQuote && <ProviderReceiptRow label="Quoted total" value={formatCurrency(quoteTotal)} />}
        <ProviderReceiptRow label="Final price" value={finalPrice != null ? formatCurrency(finalPrice) : 'Not set'} strong />
        {booking.reviewRating != null && <ProviderReceiptRow label="Rating received" value={`${booking.reviewRating}★`} />}
      </dl>
      {booking.jobDescription && (
        <p className="leading-6 text-ink-muted">{booking.jobDescription}</p>
      )}
      <div className="no-print pt-2">
        <Button variant="secondary" className="w-full" onClick={() => window.print()}>
          <Printer className="size-5" aria-hidden="true" />
          Print / Download PDF receipt
        </Button>
      </div>
    </div>
  )
}

export function ProviderPreviousJobs({ bookings, onOpenChat }) {
  const [receiptBooking, setReceiptBooking] = useState(null)
  const previous = bookings
    .filter((booking) =>
      !ACTIVE_BOOKING_STATUSES.includes(booking.status)
      || ['COMPLETED', 'CANCELLED', 'DISPUTED'].includes(booking.jobStatus)
    )
    .sort((a, b) => new Date(b.jobUpdatedAt ?? b.createdAt) - new Date(a.jobUpdatedAt ?? a.createdAt))

  if (previous.length === 0) {
    return <Card className="text-sm text-ink-muted">No previous jobs yet.</Card>
  }
  const support = supportWhatsappNumber()

  return (
    <>
    <ul className="grid min-w-0 gap-3 lg:grid-cols-2">
      {previous.map((booking) => {
        const issueMessage = [
          'Fixr support issue',
          `Booking #${booking.id}`,
          `Job: ${sentenceCase(booking.jobTitle)}`,
          `Status: ${booking.jobStatus}`,
          `Customer: ${booking.customerName ?? ''}`,
        ].join('\n')
        return (
          <li key={booking.id} className="min-w-0">
            <Card className="h-full min-w-0 space-y-3">
              <div className="min-w-0 space-y-1">
                <h3 className="break-words text-base font-semibold">{sentenceCase(booking.jobTitle)}</h3>
                <p className="break-words text-sm text-ink-muted">
                  {titleCase(booking.jobArea)} · {booking.customerName || 'Customer'} · {formatDate(booking.jobUpdatedAt ?? booking.createdAt)}
                </p>
              </div>
              <dl className="grid min-w-0 grid-cols-[auto_1fr] gap-x-3 gap-y-1 border-t border-line pt-3 text-sm">
                <dt className="text-ink-muted">Final price</dt>
                <dd className="min-w-0 break-words text-right font-medium tabular-nums">
                  {booking.agreedPrice != null ? formatCurrency(booking.agreedPrice) : 'Not set'}
                </dd>
                <dt className="text-ink-muted">Rating received</dt>
                <dd className="min-w-0 break-words text-right">
                  {booking.reviewRating != null ? `${booking.reviewRating}★` : 'Not rated'}
                </dd>
              </dl>
              <div className="flex min-w-0 flex-wrap gap-2 border-t border-line pt-3">
                <Button
                  variant="secondary"
                  onClick={() => onOpenChat(booking.jobId, booking.providerId)}
                >
                  <MessageSquare className="size-4" aria-hidden="true" />
                  Message customer
                </Button>
                {(booking.agreedPrice != null
                  || booking.callOutFee != null || booking.labor != null || booking.parts != null
                  || booking.completionPhotoUrls?.length > 0) && (
                  <Button variant="outline" onClick={() => setReceiptBooking(booking)}>
                    <FileText className="size-4" aria-hidden="true" />
                    View receipt
                  </Button>
                )}
                {support ? (
                  <a
                    href={buildWhatsAppUrl(support, issueMessage)}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex min-h-12 max-w-full items-center justify-center rounded-md border border-control bg-surface px-4 text-center text-sm font-medium text-ink transition-colors hover:bg-canvas"
                  >
                    Report an issue on WhatsApp
                  </a>
                ) : (
                  <Alert tone="info">WhatsApp support is not configured.</Alert>
                )}
              </div>
            </Card>
          </li>
        )
      })}
    </ul>
    <Sheet open={receiptBooking !== null} onClose={() => setReceiptBooking(null)} title="Job receipt">
      {receiptBooking && <ProviderReceipt booking={receiptBooking} />}
    </Sheet>
    </>
  )
}
