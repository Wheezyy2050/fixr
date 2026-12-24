import { useState } from 'react'
import { Check, Send } from 'lucide-react'
import { api } from './api'
import { tradeLabel } from './constants'
import { distanceText, postedText, sentenceCase, titleCase } from './format'
import { JobPhotoSection } from './photos'
import { amount, EMPTY_QUOTE, quoteTotal, rands } from './quote'
import { ScopeFields } from './ScopeDetails'
import { ActionDot, Alert, Button, Card, Field, Input, Select } from './ui'

/*
 * One open job on the provider side, with its own accept / quote controls.
 * Shared by the Open jobs board and the Provider Home action list, so a job
 * can be acted on from either place.
 */
export default function OpenJobCard({
  job,
  profileTrades = [],
  quoteTemplates = [],
  onClaimed,
  showActionState = true,
  className = '',
}) {
  const [busy, setBusy] = useState('')
  const [quoteOpen, setQuoteOpen] = useState(false)
  const [quote, setQuote] = useState(EMPTY_QUOTE)
  const [quoteError, setQuoteError] = useState('')
  const [error, setError] = useState('')

  const hasTrades = profileTrades.length > 0
  const wrongTrade = hasTrades && !profileTrades.includes(job.trade)

  async function accept() {
    if (busy) return
    setBusy('accept')
    setError('')
    try {
      await api('/bookings/apply', {
        method: 'POST',
        body: { jobId: job.id, mode: 'ACCEPT' },
      })
      onClaimed?.('Job accepted. It is now in your requests.')
    } catch (err) {
      if (err.status === 409) {
        setError('Already claimed by another provider. Refresh the board for the latest.')
      } else if (err.status === 403) {
        setError(err.message || 'Finish your provider profile before taking jobs.')
      } else if (err.status === 400) {
        setError(err.message || 'This job is outside your trades.')
      } else {
        setError("We couldn't accept this job. Try again.")
      }
    } finally {
      setBusy('')
    }
  }

  function startQuote() {
    setQuoteOpen(true)
    setQuote(EMPTY_QUOTE)
    setQuoteError('')
  }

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
    setQuoteError('')
    if (!quote.eta.trim()) {
      setQuoteError('Add an ETA, like "Today, 2 pm".')
      return
    }
    setBusy('quote')
    try {
      await api('/bookings/apply', {
        method: 'POST',
        body: {
          jobId: job.id,
          mode: 'QUOTE',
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
      setQuoteOpen(false)
      onClaimed?.('Quote sent. It is waiting in your requests for the customer.')
    } catch (err) {
      if (err.status === 409) {
        setQuoteError('Already claimed by another provider. Refresh the board for the latest.')
      } else if (err.status === 403) {
        setQuoteError(err.message || 'Finish your provider profile before sending quotes.')
      } else if (err.status === 400) {
        setQuoteError(err.message || 'Check the amounts and add an ETA.')
      } else {
        setQuoteError("We couldn't send your quote. Try again.")
      }
    } finally {
      setBusy('')
    }
  }

  return (
    <Card className={`space-y-3 ${className}`}>
      <div className="space-y-1.5">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <h3 className="min-w-0 flex-1 text-base font-semibold leading-snug">
            {sentenceCase(job.title)}
          </h3>
          {showActionState &&
            (wrongTrade || !hasTrades ? (
              <ActionDot muted />
            ) : (
              <ActionDot />
            ))}
        </div>
        <p className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-ink-muted">
          <span className="inline-flex items-center rounded-full bg-accent-soft px-2 py-0.5 text-[11px] font-semibold text-accent-ink ring-1 ring-inset ring-accent/10">
            {tradeLabel(job.trade)}
          </span>
          <span>{titleCase(job.area)}</span>
          <span aria-hidden="true">&middot;</span>
          <span>{postedText(job.createdAt)}</span>
          {typeof job.distanceKm === 'number' && (
            <>
              <span aria-hidden="true">&middot;</span>
              <span>{distanceText(job.distanceKm)}</span>
            </>
          )}
        </p>
      </div>

      <p className="text-sm leading-6">{job.description}</p>
      <p className="text-sm text-ink-muted">Exact address is shared after you take the job.</p>

      <JobPhotoSection jobId={job.id} kinds={['ISSUE']} />

      {quoteOpen ? (
        <form onSubmit={sendQuote} className="space-y-3 border-t border-line pt-3">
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
          {quoteError && <Alert>{quoteError}</Alert>}
          <div className="grid gap-3 sm:grid-cols-2">
            <Button type="submit" aria-busy={busy === 'quote'} disabled={Boolean(busy)}>
              {busy === 'quote' ? 'Sending...' : 'Send quote'}
            </Button>
            <Button type="button" variant="secondary" onClick={() => setQuoteOpen(false)}>
              Cancel
            </Button>
          </div>
        </form>
      ) : (
        <>
          {wrongTrade && (
            <p className="text-sm text-ink-muted">
              This job is for a {tradeLabel(job.trade)}. You can browse it, but you can only accept
              or quote jobs in your {profileTrades.length === 1 ? 'trade' : 'trades'}.
            </p>
          )}
          {error && <Alert>{error}</Alert>}
          <div className="grid gap-3 sm:grid-cols-2">
            <Button
              type="button"
              onClick={accept}
              aria-busy={busy === 'accept'}
              disabled={Boolean(busy) || wrongTrade}
            >
              <Check className="size-5" aria-hidden="true" />
              {busy === 'accept' ? 'Accepting...' : 'Accept job'}
            </Button>
            <Button
              type="button"
              variant="outline"
              onClick={startQuote}
              disabled={Boolean(busy) || wrongTrade}
            >
              <Send className="size-5" aria-hidden="true" />
              Send a quote
            </Button>
          </div>
        </>
      )}
    </Card>
  )
}
