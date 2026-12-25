import { useState } from 'react'
import { CalendarClock, CheckCircle2, MessageSquare, Navigation, Send, Wrench } from 'lucide-react'
import { api } from './api'
import { amount, EMPTY_QUOTE, quoteTotal, rands } from './quote'
import { DurationPill, ScopeFields, ScopeSummary } from './ScopeDetails'
import { buildWhatsAppUrl, supportWhatsappNumber } from './whatsapp'
import { tradeLabel } from './constants'
import { Alert, Button, Field, Input, Select, Textarea } from './ui'

function ReportIssueOnWhatsApp({ booking }) {
  const support = supportWhatsappNumber()
  const message = `Fixr support issue\nBooking #${booking.id}\nTrade: ${tradeLabel(booking.jobTrade ?? booking.providerTrades?.[0])}\nStatus: ${booking.status}\nProvider: ${booking.providerName ?? ''}\nCustomer: ${booking.customerName ?? ''}`

  return support ? (
    <a
      href={buildWhatsAppUrl(support, message)}
      target="_blank"
      rel="noopener noreferrer"
      className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-md border border-control bg-surface px-4 text-base font-medium text-ink"
    >
      <MessageSquare className="size-5" aria-hidden="true" />
      Report an issue on WhatsApp
    </a>
  ) : (
    <Alert tone="info">
      WhatsApp support is not configured. Please keep your booking details, screenshots and payment proof for support.
    </Alert>
  )
}

/*
 * Provider-side Batch A actions on one booking: send a quote, update the job
 * status, and complete the job with a customer PIN or photos.
 */
export default function ProviderBookingActions({ booking, quoteTemplates = [], onChanged }) {
  const [panel, setPanel] = useState(null)
  const [quote, setQuote] = useState(EMPTY_QUOTE)
  const [eta, setEta] = useState('')
  const [pin, setPin] = useState('')
  const [photos, setPhotos] = useState([])
  const [busy, setBusy] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [finished, setFinished] = useState(false)
  const [stage, setStage] = useState('')
  const [rescheduleWhen, setRescheduleWhen] = useState('')
  const [rescheduleNote, setRescheduleNote] = useState('')

  const hasQuote =
    booking.callOutFee != null || booking.labor != null || booking.parts != null
  const quoteParts = [
    booking.callOutFee != null ? `Call-out ${rands(booking.callOutFee)}` : null,
    booking.labor != null ? `Labor ${rands(booking.labor)}` : null,
    booking.parts != null ? `Parts ${rands(booking.parts)}` : null,
  ].filter(Boolean)
  const closed =
    booking.status === 'DECLINED' ||
    booking.status === 'CANCELLED' ||
    booking.status === 'DISPUTED'
  const completed =
    finished || booking.jobStatus === 'COMPLETED' || (booking.completionPhotoUrls?.length ?? 0) > 0

  function useTemplate(e) {
    const template = quoteTemplates.find((t) => t.name === e.target.value)
    if (!template) return
    setQuote((current) => ({
      ...current,
      callOutFee: template.callOutFee ?? '',
      labor: template.labor ?? '',
      parts: template.parts ?? '',
      eta: template.eta ?? '',
    }))
  }

  async function sendQuote(e) {
    e.preventDefault()
    if (busy) return
    setError('')
    setNotice('')
    if (!quote.eta.trim()) {
      setError('Add an ETA, like "Today, 2 pm".')
      return
    }
    setBusy('quote')
    try {
      await api(`/bookings/${booking.id}/quote`, {
        method: 'PATCH',
        body: {
          callOutFee: amount(quote.callOutFee),
          labor: amount(quote.labor),
          parts: amount(quote.parts),
          eta: quote.eta.trim(),
          includedItems: quote.includedItems ?? [],
          excludedItems: quote.excludedItems ?? [],
          estimatedDurationMinutes: quote.estimatedDurationMinutes
            ? Number(quote.estimatedDurationMinutes)
            : null,
        },
      })
      setNotice('Quote sent. The customer can now accept it.')
      setPanel(null)
      await onChanged()
    } catch (err) {
      setError(
        err.status === 409
          ? 'This request has already changed. Refresh to see the latest.'
          : err.status === 403
            ? err.message
            : "We couldn't send your quote. Try again."
      )
    } finally {
      setBusy('')
    }
  }

  async function sendReschedule(e) {
    e.preventDefault()
    if (busy) return
    setError('')
    setNotice('')
    if (!rescheduleWhen) {
      setError('Choose a new date and time.')
      return
    }
    const when = new Date(rescheduleWhen)
    if (Number.isNaN(when.getTime()) || when.getTime() <= Date.now()) {
      setError('Choose a date and time in the future.')
      return
    }
    setBusy('reschedule')
    try {
      await api(`/bookings/${booking.id}/reschedule`, {
        method: 'POST',
        body: {
          requestedFor: when.toISOString(),
          note: rescheduleNote.trim() || null,
        },
      })
      setNotice('Reschedule request sent. Waiting for the customer to confirm.')
      setRescheduleWhen('')
      setRescheduleNote('')
      setPanel(null)
      await onChanged()
    } catch (err) {
      setError(
        err.status === 409 || err.status === 400
          ? err.message
          : "We couldn't send your reschedule request. Try again."
      )
    } finally {
      setBusy('')
    }
  }

  async function updateStatus(status) {
    if (busy) return
    setError('')
    setNotice('')
    setBusy(status)
    try {
      const params = new URLSearchParams({ status })
      if (eta.trim()) params.set('eta', eta.trim())
      await api(`/bookings/${booking.id}/status?${params}`, { method: 'PATCH' })
      setNotice(
        status === 'ON_THE_WAY'
          ? 'The customer can see you are on the way.'
          : 'The customer can see the work is in progress.'
      )
      setEta('')
      setStage(status)
      await onChanged()
    } catch (err) {
      setError(
        err.status === 409
          ? 'This booking is no longer accepted, so its status cannot change.'
          : "We couldn't update the job status. Try again."
      )
    } finally {
      setBusy('')
    }
  }

  async function finishJob(e) {
    e.preventDefault()
    if (busy) return
    setError('')
    setNotice('')
    const already = booking.completionPhotoUrls?.length ?? 0
    if (!pin.trim() && photos.length === 0 && already === 0) {
      setError('Add the customer PIN or at least one photo.')
      return
    }
    if (already + photos.length > 3) {
      setError('A completion can have at most 3 photos.')
      return
    }
    const data = new FormData()
    if (pin.trim()) data.append('pin', pin.trim())
    photos.forEach((file) => data.append('files', file))
    setBusy('complete')
    try {
      await api(`/bookings/${booking.id}/complete`, { method: 'POST', body: data })
      setNotice('Job marked completed. Thank you.')
      setPin('')
      setPhotos([])
      setPanel(null)
      setFinished(true)
      await onChanged()
    } catch (err) {
      setError(
        err.status === 400
          ? 'Check the PIN and photos, then try again.'
          : "We couldn't complete this job. Try again."
      )
    } finally {
      setBusy('')
    }
  }

  if (closed) return null

  return (
    <div className="space-y-3 border-t border-line pt-3">
      {hasQuote && (
        <div className="space-y-2 rounded-md border border-line p-3">
          <p className="flex flex-wrap items-center gap-2 text-sm font-semibold">
            Your quote: <span className="tabular-nums">{rands(quoteTotal(booking))}</span>
            <DurationPill minutes={booking.estimatedDurationMinutes} />
          </p>
          <p className="text-sm text-ink-muted">{quoteParts.join(' \u00b7 ')}</p>
          {booking.eta && <p className="text-sm text-ink-muted">ETA: {booking.eta}</p>}
          <ScopeSummary
            included={booking.includedItems ?? []}
            excluded={booking.excludedItems ?? []}
          />
          {booking.status === 'QUOTED' && (
            <p className="text-sm text-ink-muted">Waiting for the customer to accept.</p>
          )}
        </div>
      )}

      {notice && <Alert tone="success">{notice}</Alert>}
      {error && <Alert>{error}</Alert>}

      {booking.status === 'PENDING' &&
        (panel === 'quote' ? (
          <form onSubmit={sendQuote} className="space-y-3">
            {quoteTemplates.length > 0 && (
              <Field label="Use a saved template">
                <Select value="" onChange={useTemplate}>
                  <option value="">Choose a template</option>
                  {quoteTemplates.map((t, index) => (
                    <option key={`${t.name}-${index}`} value={t.name}>
                      {t.name}
                    </option>
                  ))}
                </Select>
              </Field>
            )}
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Call-out fee (R)">
                <Input
                  type="number"
                  min="0"
                  step="0.01"
                  inputMode="decimal"
                  value={quote.callOutFee}
                  onChange={(e) => setQuote({ ...quote, callOutFee: e.target.value })}
                  required
                />
              </Field>
              <Field label="Labor (R)">
                <Input
                  type="number"
                  min="0"
                  step="0.01"
                  inputMode="decimal"
                  value={quote.labor}
                  onChange={(e) => setQuote({ ...quote, labor: e.target.value })}
                  required
                />
              </Field>
              <Field label="Parts (R)">
                <Input
                  type="number"
                  min="0"
                  step="0.01"
                  inputMode="decimal"
                  value={quote.parts}
                  onChange={(e) => setQuote({ ...quote, parts: e.target.value })}
                  required
                />
              </Field>
              <Field label="ETA">
                <Input
                  value={quote.eta}
                  onChange={(e) => setQuote({ ...quote, eta: e.target.value })}
                  placeholder="e.g. Today, 2 pm"
                  maxLength={120}
                  required
                />
              </Field>
            </div>
            <p className="text-sm font-semibold tabular-nums">Total: {rands(quoteTotal(quote))}</p>
            <ScopeFields value={quote} onChange={setQuote} />
            <div className="grid gap-3 sm:grid-cols-2">
              <Button type="submit" aria-busy={busy === 'quote'}>
                {busy === 'quote' ? 'Sending...' : 'Send quote'}
              </Button>
              <Button type="button" variant="secondary" onClick={() => setPanel(null)}>
                Cancel
              </Button>
            </div>
          </form>
        ) : (
          <Button
            variant="outline"
            className="w-full"
            onClick={() => {
              setError('')
              setPanel('quote')
            }}
          >
            <Send className="size-5" aria-hidden="true" />
            Send a quote
          </Button>
        ))}

      {booking.status === 'ACCEPTED' && (
        <div className="space-y-3">
          {completed ? (
            <Alert tone="success">This job is completed.</Alert>
          ) : (
            <>
              <Field label="ETA update (optional)">
                <Input
                  value={eta}
                  onChange={(e) => setEta(e.target.value)}
                  placeholder="e.g. Stuck in traffic, 30 min late"
                  maxLength={120}
                />
              </Field>
              <div className="grid gap-3 sm:grid-cols-2">
                <Button
                  variant="secondary"
                  aria-busy={busy === 'ON_THE_WAY'}
                  disabled={Boolean(busy) || stage === 'ON_THE_WAY'}
                  onClick={() => updateStatus('ON_THE_WAY')}
                >
                  <Navigation className="size-5" aria-hidden="true" />
                  On the way
                </Button>
                <Button
                  variant="secondary"
                  aria-busy={busy === 'IN_PROGRESS'}
                  disabled={Boolean(busy) || stage === 'IN_PROGRESS'}
                  onClick={() => updateStatus('IN_PROGRESS')}
                >
                  <Wrench className="size-5" aria-hidden="true" />
                  In progress
                </Button>
              </div>

              {panel === 'finish' ? (
                <form onSubmit={finishJob} className="space-y-3">
                  <Field label="Customer PIN (optional, from their job card)">
                    <Input
                      inputMode="numeric"
                      autoComplete="one-time-code"
                      value={pin}
                      onChange={(e) => setPin(e.target.value)}
                      maxLength={20}
                      placeholder="Ask the customer for their job-card PIN"
                    />
                  </Field>
                  <Field label="Completion photos (up to 3)">
                    <Input
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      multiple
                      onChange={(e) => setPhotos(Array.from(e.target.files))}
                    />
                  </Field>
                  {photos.length > 0 && (
                    <p className="text-sm text-ink-muted">
                      {photos.length} photo{photos.length === 1 ? '' : 's'} ready to upload.
                    </p>
                  )}
                  <div className="grid gap-3 sm:grid-cols-2">
                    <Button type="submit" aria-busy={busy === 'complete'}>
                      {busy === 'complete' ? 'Finishing...' : 'Mark completed'}
                    </Button>
                    <Button type="button" variant="secondary" onClick={() => setPanel(null)}>
                      Cancel
                    </Button>
                  </div>
                </form>
              ) : (
                <Button
                  variant="outline"
                  className="w-full"
                  onClick={() => {
                    setError('')
                    setPanel('finish')
                  }}
                >
                  <CheckCircle2 className="size-5" aria-hidden="true" />
                  Finish job
                </Button>
              )}

              {booking.rescheduleStatus === 'PENDING' && (
                <Alert tone="info">
                  Reschedule requested for{' '}
                  {booking.rescheduleRequestedFor
                    ? new Date(booking.rescheduleRequestedFor).toLocaleString('en-ZA', {
                        dateStyle: 'medium',
                        timeStyle: 'short',
                      })
                    : 'a new time'}
                  . Waiting for the customer to confirm.
                  {booking.rescheduleNote ? ` Note: ${booking.rescheduleNote}` : ''}
                </Alert>
              )}
              {booking.rescheduleStatus === 'APPROVED' && (
                <Alert tone="success">
                  Reschedule confirmed for{' '}
                  {booking.rescheduleRequestedFor
                    ? new Date(booking.rescheduleRequestedFor).toLocaleString('en-ZA', {
                        dateStyle: 'medium',
                        timeStyle: 'short',
                      })
                    : 'the new time'}
                  .
                </Alert>
              )}
              {booking.rescheduleStatus === 'DECLINED' && (
                <Alert tone="info">
                  The customer declined your previous reschedule request. You can propose another time.
                </Alert>
              )}

              {booking.rescheduleStatus !== 'PENDING' &&
                !['CANCELLED', 'DISPUTED'].includes(booking.jobStatus) &&
                (panel === 'reschedule' ? (
                  <form
                    onSubmit={sendReschedule}
                    className="space-y-3 rounded-md border border-line bg-surface p-3"
                  >
                    <h4 className="text-base font-semibold">Request a new time?</h4>
                    <p className="text-sm text-ink-muted">
                      The customer will be asked to confirm or decline this window.
                    </p>
                    <Field label="Proposed date and time">
                      <Input
                        type="datetime-local"
                        value={rescheduleWhen}
                        onChange={(e) => setRescheduleWhen(e.target.value)}
                        required
                      />
                    </Field>
                    <Field label="Note (optional)">
                      <Textarea
                        value={rescheduleNote}
                        onChange={(e) => setRescheduleNote(e.target.value)}
                        placeholder="e.g. Waiting on a replacement valve from supplier"
                        maxLength={500}
                        rows={2}
                      />
                    </Field>
                    <div className="grid gap-2 sm:grid-cols-2">
                      <Button
                        type="button"
                        variant="outline"
                        onClick={() => {
                          setError('')
                          setPanel(null)
                        }}
                      >
                        Keep time
                      </Button>
                      <Button
                        type="submit"
                        aria-busy={busy === 'reschedule'}
                        disabled={Boolean(busy) && busy !== 'reschedule'}
                      >
                        {busy === 'reschedule' ? 'Sending...' : 'Send request'}
                      </Button>
                    </div>
                  </form>
                ) : (
                  <Button
                    variant="outline"
                    className="w-full"
                    disabled={Boolean(busy)}
                    onClick={() => {
                      setError('')
                      setPanel('reschedule')
                    }}
                  >
                    <CalendarClock className="size-5" aria-hidden="true" />
                    Request reschedule
                  </Button>
                ))}

            </>
          )}
          <ReportIssueOnWhatsApp booking={booking} />
        </div>
      )}
    </div>
  )
}
