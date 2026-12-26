import { useEffect, useState } from 'react'
import { ArrowLeft, ArrowRight, Check, CheckCircle2, Heart, Share2, Star } from 'lucide-react'
import { api, apiUrl } from './api'
import BookingForm from './BookingForm'
import { tradesLabel } from './constants'
import { formatCurrency, formatDate, titleCase } from './format'
import { useDelayedLoading } from './hooks'
import { LoadingRegion, PageHeaderSkeleton, SkeletonBlock } from './Skeletons'
import { Alert, Button, Card, Field, IconButton, Textarea } from './ui'
import VerifiedProBadge from './VerifiedProBadge'

const AVAILABILITY = {
  ONLINE: 'Online now',
  BUSY: 'Busy right now',
  OFF_DUTY: 'Off duty',
}

/* Five stars, filled up to the rounded rating. The number is always shown in text too. */
function Stars({ value, className = 'size-4' }) {
  const rounded = Math.round(value)
  return (
    <span className="inline-flex items-center gap-0.5" aria-hidden="true">
      {[1, 2, 3, 4, 5].map((n) => (
        <Star
          key={n}
          className={`${className} ${n <= rounded ? 'fill-current text-accent' : 'text-control'}`}
        />
      ))}
    </span>
  )
}

function ReviewForm({ provider, completedJob, bookingId, onSubmitted }) {
  const [rating, setRating] = useState(0)
  const [comment, setComment] = useState('')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState(false)

  async function submit(e) {
    e.preventDefault()
    if (saving) return
    setError('')
    if (rating < 1) {
      setError('Choose a rating from 1 to 5 stars.')
      return
    }
    setSaving(true)
    try {
      const saved = await api(`/providers/${provider.id}/reviews`, {
        method: 'POST',
        body: { rating, comment: comment.trim() || null, bookingId },
      })
      setDone(true)
      onSubmitted(saved)
    } catch (err) {
      setError(
        err.status === 400
          ? 'Check your rating and keep the review under 500 characters.'
          : "We couldn't send your review. Try again."
      )
    } finally {
      setSaving(false)
    }
  }

  if (done) return <Alert tone="success">Thanks. Your review is posted.</Alert>

  return (
    <form onSubmit={submit} className="space-y-3 rounded-md border border-line bg-canvas p-4">
      <div className="space-y-1">
        <p className="font-semibold">Review your completed job</p>
        <p className="text-sm text-ink-muted">{completedJob.title}</p>
      </div>

      <fieldset className="space-y-2">
        <legend className="text-sm font-medium text-ink">Your rating</legend>
        <div className="flex flex-wrap gap-1" role="group" aria-label="Rating from 1 to 5 stars">
          {[1, 2, 3, 4, 5].map((n) => (
            <button
              key={n}
              type="button"
              aria-label={`${n} out of 5 stars`}
              aria-pressed={rating === n}
              onClick={() => setRating(n)}
              className={`inline-flex size-12 items-center justify-center rounded-md border transition-colors duration-150 ${
                rating >= n
                  ? 'border-accent bg-accent-soft text-accent'
                  : 'border-control bg-surface text-ink-muted hover:bg-canvas'
              }`}
            >
              <Star className={`size-5 ${rating >= n ? 'fill-current' : ''}`} aria-hidden="true" />
            </button>
          ))}
        </div>
      </fieldset>

      <Field label="Comment (optional)">
        <Textarea
          rows={3}
          maxLength={500}
          value={comment}
          onChange={(e) => setComment(e.target.value)}
          placeholder={`How was ${provider.fullName}'s work?`}
        />
      </Field>

      {error && <Alert>{error}</Alert>}

      <Button type="submit" className="w-full sm:w-auto" aria-busy={saving}>
        {saving ? 'Posting...' : 'Post review'}
      </Button>
    </form>
  )
}

function Reviews({ summary, provider, completedJob, bookingId, onSubmitted }) {
  return (
    <Card className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-2">
        <h3 className="text-lg font-semibold">Reviews</h3>
        {summary && summary.count > 0 && (
          <div className="flex items-center gap-2">
            <span className="text-2xl font-semibold">{summary.average.toFixed(1)}</span>
            <Stars value={summary.average} />
            <span className="text-sm text-ink-muted">
              {summary.count} {summary.count === 1 ? 'review' : 'reviews'}
            </span>
          </div>
        )}
      </div>

      {completedJob ? (
        <ReviewForm provider={provider} completedJob={completedJob} bookingId={bookingId} onSubmitted={onSubmitted} />
      ) : (
        <p className="text-sm text-ink-muted">
          You can review {provider.fullName} after a completed job with them.
        </p>
      )}

      {!summary || summary.items.length === 0 ? (
        <p className="text-sm text-ink-muted">No reviews yet.</p>
      ) : (
        <ul className="space-y-3">
          {summary.items.map((review) => (
            <li key={review.id} className="space-y-1 border-t border-line pt-3 first:border-0 first:pt-0">
              <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                <Stars value={review.rating} />
                <span className="text-sm font-medium">{review.customerName}</span>
                {review.verifiedBooking && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-surface-soft px-2 py-0.5 text-xs font-medium text-ink-muted ring-1 ring-inset ring-line">
                    <CheckCircle2 className="size-3.5 text-accent" aria-hidden="true" />
                    Verified booking
                  </span>
                )}
                <span className="text-xs text-ink-muted">{formatDate(review.createdAt)}</span>
                <span className="sr-only">{review.rating} out of 5 stars</span>
              </div>
              {review.comment && <p className="text-sm leading-6">{review.comment}</p>}
            </li>
          ))}
        </ul>
      )}
    </Card>
  )
}

export default function ProviderDetail({ providerId, jobs = [], bookings = [], onBack, onPostJob, onBooked }) {
  const [provider, setProvider] = useState(null)
  const [summary, setSummary] = useState(null)
  const [isFavorite, setIsFavorite] = useState(false)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [favBusy, setFavBusy] = useState(false)
  const [favError, setFavError] = useState('')
  const [bookNotice, setBookNotice] = useState('')
  const [shareNotice, setShareNotice] = useState('')
  const showSkeleton = useDelayedLoading(loading)

  useEffect(() => {
    if (!shareNotice) return undefined
    const id = setTimeout(() => setShareNotice(''), 2500)
    return () => clearTimeout(id)
  }, [shareNotice])

  useEffect(() => {
    window.scrollTo(0, 0)
  }, [])

  useEffect(() => {
    let cancelled = false
    Promise.all([
      api(`/providers/${providerId}`),
      api(`/providers/${providerId}/reviews`),
      api('/providers/favorites/mine'),
    ])
      .then(([profile, reviewSummary, favorites]) => {
        if (cancelled) return
        setProvider(profile)
        setSummary(reviewSummary)
        setIsFavorite(favorites.some((favorite) => favorite.id === profile.id))
        setError('')
      })
      .catch((err) => {
        if (!cancelled) {
          setError(
            err.status === 404
              ? 'This provider could not be found.'
              : "We couldn't load this provider. Try again."
          )
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [providerId, attempt])

  async function toggleFavorite() {
    if (!provider || favBusy) return
    setFavError('')
    setFavBusy(true)
    try {
      const saved = await api(`/providers/${provider.id}/favorite`, { method: 'PUT' })
      setIsFavorite(Boolean(saved))
    } catch {
      setFavError("We couldn't update your saved providers. Try again.")
    } finally {
      setFavBusy(false)
    }
  }

  function addReview(review) {
    setSummary((current) => {
      const items = [review, ...(current?.items ?? [])]
      const average = items.reduce((total, item) => total + item.rating, 0) / items.length
      return { average, count: items.length, items }
    })
  }

  /* Native share sheet where it exists; a quiet clipboard copy everywhere else. */
  async function shareProvider() {
    if (!provider) return
    const link = window.location.href
    const payload = {
      title: `${provider.fullName} on Fixr`,
      text: `${tradesLabel(provider)} in ${titleCase(provider.area)} on Fixr.`,
      url: link,
    }
    try {
      if (navigator.share) {
        await navigator.share(payload)
        return
      }
      await navigator.clipboard.writeText(link)
      setShareNotice('Link copied to clipboard.')
    } catch (err) {
      if (err?.name === 'AbortError') return
      try {
        await navigator.clipboard.writeText(link)
        setShareNotice('Link copied to clipboard.')
      } catch {
        setShareNotice('Could not copy the link. Copy it from the address bar instead.')
      }
    }
  }

  /* The CTA scrolls to the inline booking form and focuses its first control. */
  function goToBooking() {
    const target = document.getElementById('booking-entry')
    if (!target) return
    const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    target.scrollIntoView({ behavior: reduceMotion ? 'auto' : 'smooth', block: 'start' })
    requestAnimationFrame(() => {
      target.querySelector('select, textarea, input, button')?.focus({ preventScroll: true })
    })
  }

  /* Indicative call-out rate is already public on the profile payload. */
  const callOutFees = (provider?.quoteTemplates ?? [])
    .map((template) => Number(template.callOutFee))
    .filter((fee) => Number.isFinite(fee) && fee > 0)
  const indicativeRate = callOutFees.length > 0 ? Math.min(...callOutFees) : null

  const completedBooking = provider
    ? bookings.find((booking) =>
        booking.providerId === provider.id
        && booking.status === 'ACCEPTED'
        && booking.jobStatus === 'COMPLETED'
        && !booking.reviewed
      )
    : null
  const completedJob = completedBooking
    ? jobs.find((job) => job.id === completedBooking.jobId)
    : null

  return (
    <section className="space-y-4 pb-20">
      <div className="flex items-center justify-between gap-2">
        <IconButton label="Back to providers" onClick={onBack} autoFocus>
          <ArrowLeft className="size-5" aria-hidden="true" />
        </IconButton>
        {provider && (
          <div className="flex items-center gap-2">
            <IconButton
              label={isFavorite ? 'Remove from saved providers' : 'Save provider'}
              aria-pressed={isFavorite}
              aria-busy={favBusy}
              disabled={favBusy}
              onClick={toggleFavorite}
            >
              <Heart
                className={`size-5 transition-[transform,color] duration-200 ${
                  isFavorite ? 'scale-110 fill-current text-accent' : ''
                }`}
                aria-hidden="true"
              />
            </IconButton>
            <IconButton label="Share this provider" onClick={shareProvider}>
              <Share2 className="size-5" aria-hidden="true" />
            </IconButton>
          </div>
        )}
      </div>

      {favError && <Alert>{favError}</Alert>}
      {shareNotice && (
        <p role="status" className="fade-in flex items-center gap-2 text-sm text-ink-muted">
          <Check className="size-4 shrink-0" aria-hidden="true" />
          {shareNotice}
        </p>
      )}

      {showSkeleton ? (
        <LoadingRegion label="Loading provider profile" className="space-y-4">
          <PageHeaderSkeleton />
          <Card className="space-y-2">
            <SkeletonBlock className="h-4 w-1/3" />
            <SkeletonBlock className="h-4 w-full" />
            <SkeletonBlock className="h-4 w-5/6" />
          </Card>
          <Card className="space-y-2">
            <SkeletonBlock className="h-4 w-1/4" />
            <SkeletonBlock className="h-24 w-full" />
          </Card>
        </LoadingRegion>
      ) : error ? (
        <Card className="space-y-3">
          <Alert>{error}</Alert>
          <Button
            onClick={() => {
              setLoading(true)
              setAttempt((n) => n + 1)
            }}
          >
            Try again
          </Button>
        </Card>
      ) : provider ? (
        <>
          <Card className="space-y-3">
            <div className="flex items-start gap-3">
              <span
                aria-hidden="true"
                className="grid size-12 shrink-0 place-items-center rounded-[8px] bg-ink text-sm font-bold text-white"
              >
                {provider.fullName
                  .split(/\s+/)
                  .slice(0, 2)
                  .map((part) => part[0])
                  .join('')
                  .toUpperCase()}
              </span>
              <div className="min-w-0 flex-1 space-y-0.5">
                <div className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
                  <h2 className="min-w-0 text-xl font-bold tracking-tight">
                    {provider.fullName}
                  </h2>
                  <VerifiedProBadge provider={provider} />
                </div>
                <p className="text-sm text-ink-muted">
                  {tradesLabel(provider)} &middot; {titleCase(provider.area)}
                </p>
                <div className="flex flex-wrap items-center gap-x-3 gap-y-0.5 text-xs text-ink-muted">
                  <span className="inline-flex items-center gap-1.5">
                    <span
                      aria-hidden="true"
                      className={`size-1.5 rounded-full ${
                        provider.availability === 'ONLINE'
                          ? 'bg-signal'
                          : provider.availability === 'BUSY'
                            ? 'bg-accent'
                            : 'bg-control'
                      }`}
                    />
                    {AVAILABILITY[provider.availability] ?? provider.availability}
                  </span>
                  {provider.yearsExperience > 0 && (
                    <span>
                      {provider.yearsExperience}{' '}
                      {provider.yearsExperience === 1 ? 'year' : 'years'} of experience
                    </span>
                  )}
                  <span>Covers up to {provider.serviceRadiusKm} km</span>
                </div>
              </div>
            </div>
            <div className="space-y-1 border-t border-line pt-3">
              <h3 className="text-sm font-semibold">About</h3>
              <p className="max-w-prose text-sm leading-6">
                {provider.bio || <span className="text-ink-muted">No bio yet.</span>}
              </p>
            </div>
          </Card>

          <div className="space-y-4 lg:grid lg:grid-cols-[3fr_2fr] lg:items-start lg:gap-6 lg:space-y-0">
            <Card id="booking-entry" className="scroll-mt-24 space-y-3 lg:order-2">
              <h3 className="text-lg font-semibold">Book {provider.fullName}</h3>
              {bookNotice && <Alert tone="success">{bookNotice}</Alert>}
              <BookingForm
                provider={provider}
                jobs={jobs}
                onPostJob={onPostJob}
                onSent={(sent) => {
                  setBookNotice(`Request sent to ${sent.fullName}.`)
                  onBooked?.()
                }}
              />
              <p className="text-[11px] leading-5 text-ink-muted">
                Fixr connects customers and providers directly. Customers should confirm any required
                trade registrations themselves.
              </p>
            </Card>

            <div className="space-y-4 lg:order-1">
              {provider.portfolioPhotoUrls?.length > 0 && (
                <Card className="space-y-3">
                  <h3 className="text-lg font-semibold">Portfolio</h3>
                  <div className="grid grid-cols-3 gap-2 sm:grid-cols-4">
                    {provider.portfolioPhotoUrls.map((url) => (
                      <a key={url} href={apiUrl(url)} target="_blank" rel="noreferrer">
                        <img
                          src={apiUrl(url)}
                          alt={`Work sample from ${provider.fullName}`}
                          loading="lazy"
                          className="aspect-square w-full rounded-md border border-line object-cover"
                        />
                      </a>
                    ))}
                  </div>
                </Card>
              )}

              <Reviews
                summary={summary}
                provider={provider}
                completedJob={completedJob}
                bookingId={completedBooking?.id}
                onSubmitted={(review) => {
                  addReview(review)
                  onBooked?.()
                }}
              />
            </div>
          </div>

          {/* Sticky booking bar: sits above the mobile tab bar, flush on desktop. */}
          <div
            role="region"
            aria-label="Booking actions"
            className="fixed inset-x-0 bottom-[calc(var(--bottom-nav-height)+env(safe-area-inset-bottom))] z-40 border-t border-line bg-surface md:bottom-0 md:left-[220px]"
          >
            <div className="mx-auto flex max-w-[960px] items-center justify-between gap-3 px-4 py-2.5 md:px-6">
              <div className="min-w-0">
                <p className="text-[11px] font-medium text-ink-muted">
                  {indicativeRate !== null ? 'Call-out from' : 'Pricing'}
                </p>
                <p className="truncate text-base font-semibold tabular-nums">
                  {indicativeRate !== null ? formatCurrency(indicativeRate) : 'Request quote'}
                </p>
              </div>
              <Button className="shrink-0" onClick={goToBooking}>
                Book pro
                <ArrowRight className="size-5" aria-hidden="true" />
              </Button>
            </div>
          </div>
        </>
      ) : null}
    </section>
  )
}
