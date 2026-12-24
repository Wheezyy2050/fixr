import { useState } from 'react'
import { api } from './api'
import { providerTrades, tradeLabel } from './constants'
import { Alert, Button, Field, Select, Textarea } from './ui'

/*
 * The booking request form, shared by the Find tab and the provider detail
 * view. It picks an open job that matches any of the provider's trades.
 */
export default function BookingForm({ provider, jobs = [], onSent, onPostJob }) {
  const trades = providerTrades(provider)
  const matching = jobs.filter(
    (job) => job.status === 'OPEN' && trades.includes(job.trade)
  )
  const [jobId, setJobId] = useState('')
  const [message, setMessage] = useState('')
  const [sending, setSending] = useState(false)
  const [error, setError] = useState('')

  const chosenJobId = matching.some((job) => String(job.id) === String(jobId))
    ? jobId
    : (matching[0]?.id ?? '')

  async function send(e) {
    e.preventDefault()
    if (sending) return
    setError('')
    if (!chosenJobId) {
      setError('Select a job to send this request for.')
      return
    }
    if (message.length > 500) {
      setError('Message must be 500 characters or less.')
      return
    }
    setSending(true)
    try {
      await api('/bookings', {
        method: 'POST',
        body: {
          jobId: Number(chosenJobId),
          providerId: provider.id,
          message: message.trim() || null,
        },
      })
      onSent?.(provider)
    } catch (err) {
      setError(
        err.status === 409
          ? 'You already sent this provider a request for that job, or the job is no longer open.'
          : err.status === 400
            ? "This provider's trade doesn't match the job."
            : "We couldn't send your request. Try again."
      )
    } finally {
      setSending(false)
    }
  }

  if (matching.length === 0) {
    return (
      <div className="space-y-3">
        <Alert tone="info">
          {trades.length === 1
            ? `You need an open ${tradeLabel(trades[0])} job to book ${provider.fullName}.`
            : `You need an open job in one of your trades to book ${provider.fullName}.`}
        </Alert>
        {onPostJob && (
          <Button type="button" className="w-full" onClick={() => onPostJob(provider.trade)}>
            Post a job
          </Button>
        )}
      </div>
    )
  }

  return (
    <form onSubmit={send} className="space-y-4" noValidate>
      <Field label="Which job is this for?">
        <Select value={chosenJobId} onChange={(e) => setJobId(e.target.value)}>
          {matching.map((job) => (
            <option key={job.id} value={job.id}>{job.title}</option>
          ))}
        </Select>
      </Field>
      <Field label="Message (optional)">
        <Textarea
          rows={3}
          maxLength={500}
          value={message}
          onChange={(e) => setMessage(e.target.value)}
          placeholder="e.g. Can you come Saturday morning?"
        />
      </Field>

      {error && <Alert>{error}</Alert>}

      <Button type="submit" className="w-full" aria-busy={sending}>
        {sending ? 'Sending...' : 'Send request'}
      </Button>
    </form>
  )
}
