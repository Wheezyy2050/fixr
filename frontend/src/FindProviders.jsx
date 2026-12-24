import { useEffect, useRef, useState } from 'react'
import { X } from 'lucide-react'
import { api } from './api'
import BookingForm from './BookingForm'
import CategoryTabs from './CategoryTabs'
import { RADII, tradeLabel, tradesLabel } from './constants'
import { distanceText, titleCase } from './format'
import { useDelayedLoading } from './hooks'
import LocationControl from './LocationControl'
import VerifiedProBadge from './VerifiedProBadge'
import Sheet from './sheet'
import { LoadingRegion, ProviderCardSkeleton, SkeletonBlock } from './Skeletons'
import {
  Alert, Button, Field, IconButton, Input, PageHeader, Select,
} from './ui'

const PAGE_SIZE = 10
const EMPTY_FILTERS = { area: '', trade: '', lat: null, lng: null, maxKm: '' }

export default function FindProviders({ jobs, onPostJob, onOpenProvider, initialTrade = '' }) {
  const [areaInput, setAreaInput] = useState('')
  const [applied, setApplied] = useState({ ...EMPTY_FILTERS, trade: initialTrade })
  const [page, setPage] = useState(0)
  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const [selected, setSelected] = useState(null)
  const searchRef = useRef(null)
  const showSkeleton = useDelayedLoading(result === null && loading)

  useEffect(() => {
    let cancelled = false
    const params = new URLSearchParams({ page, size: PAGE_SIZE })
    if (applied.trade) params.set('trade', applied.trade)
    if (applied.area) params.set('area', applied.area)
    if (applied.lat !== null) {
      params.set('lat', applied.lat)
      params.set('lng', applied.lng)
      if (applied.maxKm) params.set('maxKm', applied.maxKm)
    }

    api(`/providers?${params}`)
      .then((data) => {
        if (cancelled) return
        setResult(data)
        setError('')
      })
      .catch(() => {
        if (!cancelled) setError("We couldn't load providers. Try again.")
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })

    return () => {
      cancelled = true
    }
  }, [applied, page])

  /* Press / to jump to search, unless you're already typing. */
  useEffect(() => {
    function onKey(e) {
      const tag = document.activeElement?.tagName
      if (e.key === '/' && tag !== 'INPUT' && tag !== 'TEXTAREA' && tag !== 'SELECT') {
        e.preventDefault()
        searchRef.current?.focus()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  function refresh(next) {
    setLoading(true)
    setPage(0)
    setApplied(next)
  }

  const search = (e) => {
    e.preventDefault()
    refresh({ ...applied, area: areaInput.trim() })
  }
  const setTrade = (trade) => refresh({ ...applied, trade })
  const setRadius = (maxKm) => refresh({ ...applied, maxKm })
  const setCoords = (c) =>
    refresh({
      ...applied,
      lat: c ? c.latitude : null,
      lng: c ? c.longitude : null,
      maxKm: c ? applied.maxKm : '',
    })

  function clearSearch() {
    setAreaInput('')
    if (applied.area) refresh({ ...applied, area: '' })
    searchRef.current?.focus()
  }

  function clearAll() {
    setAreaInput('')
    refresh(EMPTY_FILTERS)
  }

  function goToPage(next) {
    setLoading(true)
    setPage(next)
  }

  /* Booking slide-over */
  function openBooking(provider) {
    setNotice('')
    setSelected(provider)
  }

  const items = result?.items ?? []
  const total = result?.totalElements ?? 0
  const totalPages = Math.max(result?.totalPages ?? 1, 1)
  const nearMe = applied.lat !== null
  const filtered = Boolean(applied.trade || applied.area || nearMe)
  const coords = nearMe ? { latitude: applied.lat, longitude: applied.lng } : null

  const word = applied.trade ? tradeLabel(applied.trade).toLowerCase() : 'provider'
  let countText = `${total} ${total === 1 ? word : `${word}s`}`
  if (applied.area) countText += ` near ${titleCase(applied.area)}`
  else if (nearMe) countText += ' near you'

  const chips = []
  if (applied.area) {
    chips.push({ key: 'area', label: `Area: ${applied.area}` })
  }
  if (nearMe) {
    chips.push({
      key: 'near',
      label: `Near me${applied.maxKm ? `, within ${applied.maxKm} km` : ''}`,
    })
  }

  /* Cleared from the click handler, so the search ref is never read during render. */
  function clearChip(key) {
    if (key === 'area') clearSearch()
    else if (key === 'near') setCoords(null)
  }

  return (
    <section className="space-y-4">
      <PageHeader
        eyebrow="Discover"
        title="Find a provider"
        description="Pick a trade, then search by area or use your location."
      />

      {notice && <Alert tone="success">{notice}</Alert>}
      {error && <Alert>{error}</Alert>}

      <CategoryTabs value={applied.trade} onChange={setTrade} panelId="providers-panel" />

      <form onSubmit={search} role="search" className="space-y-1.5">
        <label htmlFor="area-search" className="block text-sm font-medium text-ink">
          Search by suburb or area
        </label>
        <div className="flex gap-2">
          <div className="relative min-w-0 flex-1">
            <Input
              id="area-search"
              ref={searchRef}
              type="text"
              inputMode="search"
              enterKeyHint="search"
              autoComplete="off"
              value={areaInput}
              onChange={(e) => setAreaInput(e.target.value)}
              placeholder="e.g. Midrand"
              className={areaInput ? 'pe-12' : ''}
            />
            {areaInput && (
              <IconButton
                ghost
                wrapperClassName="absolute right-0 top-0"
                label="Clear search"
                onClick={clearSearch}
              >
                <X className="size-5" aria-hidden="true" />
              </IconButton>
            )}
          </div>
          <Button type="submit">Search</Button>
        </div>
      </form>

      <LocationControl
        purpose="Optional. Fixr uses your location only to sort providers by distance. We don't save it."
        coords={coords}
        onChange={setCoords}
        doneText="Using your location"
      />

      {nearMe && (
        <Field label="How far">
          <Select value={applied.maxKm} onChange={(e) => setRadius(e.target.value)}>
            <option value="">Any distance</option>
            {RADII.map((km) => (
              <option key={km} value={km}>Within {km} km</option>
            ))}
          </Select>
        </Field>
      )}

      {chips.length > 0 && (
        <div className="flex flex-wrap items-center gap-2">
          {chips.map((c) => (
            <button
              key={c.key}
              type="button"
              onClick={() => clearChip(c.key)}
              aria-label={`Remove filter ${c.label}`}
              className="inline-flex min-h-12 items-center gap-1.5 rounded-md border border-control bg-surface px-3 text-sm text-ink transition-colors duration-150 hover:bg-canvas"
            >
              {c.label}
              <X className="size-4" aria-hidden="true" />
            </button>
          ))}
        </div>
      )}

      {result ? (
        <p className="text-sm text-ink-muted" aria-live="polite">
          {countText}
        </p>
      ) : showSkeleton ? (
        <SkeletonBlock className="h-4 w-40" />
      ) : null}

      <div
        id="providers-panel"
        role="tabpanel"
        aria-labelledby={`trade-tab-${applied.trade || 'all'}`}
        aria-busy={loading}
        className={`overflow-hidden rounded-md border border-line bg-surface transition-opacity duration-150 ${
          loading && result ? 'opacity-60' : ''
        }`}
      >
        {showSkeleton ? (
          <LoadingRegion label="Loading providers" className="divide-y divide-line">
            <ProviderCardSkeleton />
            <ProviderCardSkeleton />
            <ProviderCardSkeleton />
          </LoadingRegion>
        ) : !result ? (
          <div className="min-h-32" />
        ) : items.length === 0 ? (
          <div className="space-y-3 p-6 text-center">
            <h3 className="text-base font-semibold">
              {filtered ? 'No providers match your search' : 'No providers yet'}
            </h3>
            <p className="text-sm text-ink-muted">
              {filtered
                ? 'Try a nearby area, a wider distance, or a different trade.'
                : 'Tradespeople appear here once they finish their profile.'}
            </p>
            <Button type="button" onClick={filtered ? clearAll : () => refresh({ ...applied })}>
              {filtered ? 'Clear all filters' : 'Check again'}
            </Button>
          </div>
        ) : (
          <ul className="divide-y divide-line">
            {items.map((p) => (
              <li key={p.id} className="flex items-start justify-between gap-3 p-4 md:px-6">
                <div className="min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                    <h3 className="text-base font-semibold">{p.fullName}</h3>
                    <VerifiedProBadge provider={p} compact />
                    {typeof p.distanceKm === 'number' && (
                      <span className="inline-flex rounded-md border border-control px-2 py-0.5 text-xs text-ink">
                        {distanceText(p.distanceKm)}
                      </span>
                    )}
                  </div>
                  <p className="text-sm text-ink-muted">
                    {tradesLabel(p)} &middot; {titleCase(p.area)}
                    {p.yearsExperience > 0 &&
                      ` \u00b7 ${p.yearsExperience} ${p.yearsExperience === 1 ? 'year' : 'years'}`}
                  </p>
                  {p.bio && <p className="line-clamp-2 text-sm leading-6">{p.bio}</p>}
                </div>
                <div className="flex shrink-0 flex-col gap-2">
                  <Button
                    type="button"
                    variant="secondary"
                    aria-label={`View ${p.fullName}'s profile`}
                    onClick={() => onOpenProvider?.(p.id)}
                  >
                    Profile
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    aria-label={`Book ${p.fullName}`}
                    onClick={() => openBooking(p)}
                  >
                    Book
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>

      <nav aria-label="Pagination" className="flex items-center justify-between gap-3">
        <Button
          type="button"
          variant="secondary"
          disabled={page === 0 || loading}
          onClick={() => goToPage(page - 1)}
        >
          Previous
        </Button>
        <p className="text-sm text-ink-muted">
          Page {page + 1} of {totalPages}
        </p>
        <Button
          type="button"
          variant="secondary"
          disabled={page + 1 >= totalPages || loading}
          onClick={() => goToPage(page + 1)}
        >
          Next
        </Button>
      </nav>

      <Sheet
        open={selected !== null}
        onClose={() => setSelected(null)}
        title={selected ? `Book ${selected.fullName}` : 'Book'}
      >
        {selected && (
          <BookingForm
            key={selected.id}
            provider={selected}
            jobs={jobs}
            onPostJob={(trade) => {
              setSelected(null)
              onPostJob(trade)
            }}
            onSent={(provider) => {
              setNotice(
                `Request sent to ${provider.fullName}. When they accept, your job shows as Booked.`
              )
              setSelected(null)
            }}
          />
        )}
      </Sheet>
    </section>
  )
}
