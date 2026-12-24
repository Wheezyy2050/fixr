import { useState } from 'react'
import { api } from './api'
import { formatCurrency } from './format'
import { Alert, Button, Field, Input } from './ui'

const ACTIVE_BOOKING_STATUSES = ['PENDING', 'ACCEPTED']
const ACTIVE_JOB_STATUSES = ['OPEN', 'BOOKED', 'ON_THE_WAY', 'IN_PROGRESS']

export default function AgreedPriceEditor({ booking, onChanged }) {
  const [editing, setEditing] = useState(false)
  const [price, setPrice] = useState('')
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const completed = booking.jobStatus === 'COMPLETED'
  const active = ACTIVE_BOOKING_STATUSES.includes(booking.status)
    && ACTIVE_JOB_STATUSES.includes(booking.jobStatus)

  if (!completed && !active) return null

  async function save(e) {
    e.preventDefault()
    if (busy) return
    setBusy(true)
    setError('')
    try {
      await api(`/bookings/${booking.id}/price`, {
        method: 'PATCH',
        body: { price: Number(price), note },
      })
      setEditing(false)
      await onChanged()
    } catch (err) {
      setError(
        err.status === 400
          ? 'Enter a positive price with up to two decimal places.'
          : err.status === 403
            ? err.message
            : err.status === 409
              ? 'This booking is no longer active, so its price cannot change.'
              : "We couldn't save the price. Try again."
      )
    } finally {
      setBusy(false)
    }
  }

  function openEditor() {
    setPrice(booking.agreedPrice ?? '')
    setNote(booking.agreedPriceNote ?? '')
    setError('')
    setEditing(true)
  }

  const approvalStatus = booking.agreedPrice != null ? (booking.agreedPriceStatus ?? 'PENDING') : null

  return (
    <section className="space-y-2 border-t border-line pt-3" aria-label="Agreed price">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="min-w-0 space-y-1">
          <p className="text-sm font-semibold">Agreed price</p>
          {booking.agreedPrice != null ? (
            <p className="text-base font-bold tabular-nums">
              {completed ? 'Final price: ' : ''}{formatCurrency(booking.agreedPrice)}
            </p>
          ) : (
            <p className="text-sm text-ink-muted">
              {completed ? 'Final price: Not set' : 'Not priced yet — set after reviewing photos or chatting'}
            </p>
          )}
          {booking.agreedPrice != null && approvalStatus === 'PENDING' && !completed && (
            <p>
              <span className="inline-flex rounded-full bg-surface-soft px-2.5 py-1 text-xs font-semibold text-ink-muted ring-1 ring-line">
                Waiting for customer to agree
              </span>
            </p>
          )}
          {booking.agreedPrice != null && approvalStatus === 'APPROVED' && (
            <p>
              <span className="inline-flex rounded-full bg-accent px-2.5 py-1 text-xs font-semibold text-white">
                Customer agreed
              </span>
            </p>
          )}
          {booking.agreedPrice != null && approvalStatus === 'DECLINED' && !completed && (
            <div className="space-y-1">
              <p>
                <span className="inline-flex rounded-full bg-surface-soft px-2.5 py-1 text-xs font-semibold text-ink-muted ring-1 ring-line">
                  Customer declined
                </span>
              </p>
              {booking.priceDeclineReason && (
                <p className="text-sm text-ink-muted">
                  Customer reason: {booking.priceDeclineReason}
                </p>
              )}
            </div>
          )}
        </div>
        {active && !editing && (
          <Button variant="outline" onClick={openEditor}>
            {approvalStatus === 'DECLINED'
              ? 'Send new price'
              : booking.agreedPrice != null ? 'Update' : 'Set price'}
          </Button>
        )}
      </div>

      {editing && (
        <form onSubmit={save} className="space-y-3 rounded-md border border-line bg-surface-soft p-3">
          <Field label="Price (R)">
            <Input
              type="number"
              min="0.01"
              max="9999999999.99"
              step="0.01"
              inputMode="decimal"
              value={price}
              onChange={(e) => setPrice(e.target.value)}
              required
            />
          </Field>
          <Field label="Note (optional)">
            <Input
              value={note}
              onChange={(e) => setNote(e.target.value)}
              maxLength={200}
              placeholder="e.g. Call-out, labor and parts"
            />
          </Field>
          {error && <Alert>{error}</Alert>}
          <div className="grid gap-2 sm:grid-cols-2">
            <Button type="submit" aria-busy={busy}>
              {busy ? 'Saving...' : 'Save price'}
            </Button>
            <Button type="button" variant="secondary" disabled={busy} onClick={() => setEditing(false)}>
              Cancel
            </Button>
          </div>
        </form>
      )}
    </section>
  )
}
