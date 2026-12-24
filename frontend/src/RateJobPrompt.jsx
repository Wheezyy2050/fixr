import { useState } from 'react'
import { Star } from 'lucide-react'
import { api } from './api'
import { formatDate, sentenceCase } from './format'
import Sheet from './sheet'
import { Alert, Button, Field, Textarea } from './ui'

const PRAISE = ['On time', 'Great quality', 'Fair price', 'Friendly']

export default function RateJobPrompt({ booking, onClose, onSubmitted }) {
  const [rating, setRating] = useState(0)
  const [praise, setPraise] = useState([])
  const [comment, setComment] = useState('')
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  if (!booking) return null

  async function submit(event) {
    event.preventDefault()
    if (saving) return
    if (rating < 1) {
      setError('Choose a rating from 1 to 5 stars.')
      return
    }
    setSaving(true)
    setError('')
    const reviewComment = [praise.join(', '), comment.trim()].filter(Boolean).join('. ').slice(0, 500)
    try {
      await api(`/providers/${booking.providerId}/reviews`, {
        method: 'POST',
        body: { bookingId: booking.id, rating, comment: reviewComment || null },
      })
      onSubmitted?.(booking.id)
    } catch (err) {
      setError(err.status === 409
        ? 'This job has already been rated.'
        : "We couldn't send your rating. Try again.")
    } finally {
      setSaving(false)
    }
  }

  return (
    <Sheet open onClose={onClose} title="Rate your pro">
      <form onSubmit={submit} className="space-y-5">
        <div className="space-y-1">
          <p className="text-lg font-semibold">How was {booking.providerName || 'your pro'}?</p>
          <p className="text-sm text-ink-muted">
            {sentenceCase(booking.jobTitle)} · {formatDate(booking.createdAt)}
          </p>
        </div>

        <fieldset className="space-y-2">
          <legend className="text-sm font-medium">Your rating</legend>
          <div className="flex gap-2" role="group" aria-label="Choose a rating from 1 to 5 stars">
            {[1, 2, 3, 4, 5].map((value) => (
              <button
                key={value}
                type="button"
                aria-label={`${value} out of 5 stars`}
                aria-pressed={rating === value}
                onClick={() => setRating(value)}
                className={`grid size-12 place-items-center rounded-md border transition-[transform,color,background-color,border-color] duration-200 active:scale-95 ${
                  value <= rating
                    ? 'scale-105 border-accent bg-accent-soft text-accent'
                    : 'border-control bg-surface text-ink-muted hover:border-accent/60'
                }`}
              >
                <Star className={`size-5 transition-transform duration-200 ${value <= rating ? 'scale-110 fill-current' : ''}`} aria-hidden="true" />
              </button>
            ))}
          </div>
        </fieldset>

        <fieldset className="space-y-2">
          <legend className="text-sm font-medium">What stood out? <span className="font-normal text-ink-muted">(optional)</span></legend>
          <div className="flex flex-wrap gap-2">
            {PRAISE.map((label) => {
              const selected = praise.includes(label)
              return (
                <button
                  key={label}
                  type="button"
                  aria-pressed={selected}
                  onClick={() => setPraise((current) => selected
                    ? current.filter((item) => item !== label)
                    : [...current, label])}
                  className={`min-h-11 rounded-md border px-3 text-sm transition-colors duration-150 ${
                    selected ? 'border-accent bg-accent-soft text-accent' : 'border-control bg-surface text-ink hover:border-accent/60'
                  }`}
                >
                  {label}
                </button>
              )
            })}
          </div>
        </fieldset>

        <Field label="Comment (optional)">
          <Textarea
            rows={4}
            maxLength={500}
            value={comment}
            onChange={(event) => setComment(event.target.value)}
            placeholder="Share a little more about the work"
          />
        </Field>

        {error && <Alert>{error}</Alert>}
        <Button type="submit" className="w-full" aria-busy={saving}>
          {saving ? 'Sending rating…' : 'Submit rating'}
        </Button>
      </form>
    </Sheet>
  )
}
