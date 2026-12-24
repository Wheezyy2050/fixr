import { useEffect, useState } from 'react'
import { Heart } from 'lucide-react'
import { api } from './api'
import { TRADES, providerTrades, tradesLabel } from './constants'
import { titleCase } from './format'
import { useDelayedLoading } from './hooks'
import { LoadingRegion, ProviderCardSkeleton } from './Skeletons'
import { Alert, Button, Card, Field, Input, PageHeader, Select } from './ui'

export default function Favorites({ onOpenProvider, onBookAgain, onFind }) {
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [query, setQuery] = useState('')
  const [trade, setTrade] = useState('')
  const [busyId, setBusyId] = useState(null)
  const [actionError, setActionError] = useState('')
  const showSkeleton = useDelayedLoading(loading && items.length === 0)

  useEffect(() => {
    let cancelled = false
    api('/providers/favorites/mine')
      .then((data) => {
        if (!cancelled) {
          setItems(data)
          setError('')
        }
      })
      .catch(() => {
        if (!cancelled) setError("We couldn't load your saved providers. Try again.")
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [attempt])

  async function remove(id) {
    if (busyId !== null) return
    setBusyId(id)
    setActionError('')
    try {
      const stillFavorite = await api(`/providers/${id}/favorite`, { method: 'PUT' })
      if (!stillFavorite) setItems((current) => current.filter((p) => p.id !== id))
    } catch {
      setActionError("We couldn't remove this provider. Try again.")
    } finally {
      setBusyId(null)
    }
  }

  const needle = query.trim().toLowerCase()
  const filtered = items.filter((p) => {
    const matchesTrade = !trade || providerTrades(p).includes(trade)
    const matchesText =
      !needle ||
      p.fullName.toLowerCase().includes(needle) ||
      (p.area ?? '').toLowerCase().includes(needle) ||
      (p.bio ?? '').toLowerCase().includes(needle)
    return matchesTrade && matchesText
  })
  const filtering = Boolean(needle || trade)

  return (
    <section className="space-y-4">
      <PageHeader
        eyebrow="Your shortlist"
        title="Saved providers"
        description="Tradespeople you saved from their profile. Open one to book them again."
      />

      {actionError && <Alert>{actionError}</Alert>}

      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Search saved providers">
          <Input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Name or area"
          />
        </Field>
        <Field label="Trade">
          <Select value={trade} onChange={(e) => setTrade(e.target.value)}>
            <option value="">All trades</option>
            {TRADES.map((t) => (
              <option key={t.value} value={t.value}>{t.label}</option>
            ))}
          </Select>
        </Field>
      </div>

      {error ? (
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
      ) : showSkeleton ? (
        <LoadingRegion label="Loading saved providers" className="space-y-3">
          <div className="rounded-md border border-line bg-surface">
            <ProviderCardSkeleton />
            <ProviderCardSkeleton />
          </div>
        </LoadingRegion>
      ) : items.length === 0 ? (
        <Card className="space-y-3 text-center">
          <h3 className="text-base font-semibold">No saved providers yet</h3>
          <p className="text-sm text-ink-muted">
            Open a tradesperson's profile and tap Save to keep them here.
          </p>
          <Button onClick={onFind}>Find a provider</Button>
        </Card>
      ) : filtered.length === 0 ? (
        <Card className="space-y-3 text-center">
          <h3 className="text-base font-semibold">No saved providers match your filters</h3>
          <p className="text-sm text-ink-muted">Try another trade or a different search.</p>
          <Button
            variant="secondary"
            onClick={() => {
              setQuery('')
              setTrade('')
            }}
          >
            Clear filters
          </Button>
        </Card>
      ) : (
        <>
          <p className="text-sm text-ink-muted" aria-live="polite">
            {filtering
              ? `${filtered.length} of ${items.length} saved ${
                  items.length === 1 ? 'provider matches' : 'providers match'
                } your filters`
              : `${items.length} saved ${items.length === 1 ? 'provider' : 'providers'}`}
          </p>
          <ul className="space-y-3 md:grid md:grid-cols-2 md:items-stretch md:gap-4 md:space-y-0">
            {filtered.map((p) => (
              <li key={p.id} className="min-w-0">
                <Card className="flex h-full flex-col gap-3">
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                      <h3 className="text-base font-semibold">{p.fullName}</h3>
                    </div>
                    <p className="text-sm text-ink-muted">
                      {tradesLabel(p)} &middot; {titleCase(p.area)}
                    </p>
                    {p.bio && <p className="line-clamp-2 text-sm leading-6">{p.bio}</p>}
                  </div>
                  <div className="mt-auto grid grid-cols-1 gap-2 sm:grid-cols-2">
                    <Button variant="outline" className="px-3" onClick={() => onOpenProvider(p.id)}>
                      View profile
                    </Button>
                    {p.trade && onBookAgain && (
                      <Button
                        variant="outline"
                        className="px-3"
                        aria-label={`Book ${p.fullName} again`}
                        onClick={() => onBookAgain({ trade: p.trade, area: p.area })}
                      >
                        Book again
                      </Button>
                    )}
                    <Button
                      variant="secondary"
                      className="px-3"
                      aria-busy={busyId === p.id}
                      disabled={busyId !== null}
                      onClick={() => remove(p.id)}
                    >
                      <Heart className="size-5 fill-current" aria-hidden="true" />
                      {busyId === p.id ? 'Removing...' : 'Remove'}
                    </Button>
                  </div>
                </Card>
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  )
}
