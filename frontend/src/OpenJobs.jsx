import { useCallback, useEffect, useRef, useState } from 'react'
import { RefreshCw } from 'lucide-react'
import { api } from './api'
import { OPEN_JOB_FILTERS, TRADES } from './constants'
import { usePolling } from './hooks'
import OpenJobCard from './OpenJobCard'
import { JobCardSkeleton, SkeletonList } from './Skeletons'
import { Alert, Button, Card, PageHeader, Select } from './ui'

/*
 * Provider-side board of unassigned customer jobs. Taking a job creates a
 * booking, so the accepted/claimed job then lives in the Requests tab.
 */
export default function OpenJobs({ profileTrades = [], quoteTemplates = [], onClaimed }) {
  const [filter, setFilter] = useState('ALL')
  const [jobs, setJobs] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const requestId = useRef(0)

  const hasTrades = profileTrades.length > 0
  const queryFor = (nextFilter) => {
    const values = nextFilter === 'ALL' ? [] : nextFilter === 'MINE' ? profileTrades : [nextFilter]
    const params = new URLSearchParams()
    values.forEach((value) => params.append('trade', value))
    const query = params.toString()
    return query ? `?${query}` : ''
  }
  const tradeParam = queryFor(filter)
  const matching = Boolean(tradeParam)

  const load = useCallback(
    async ({ silent = false } = {}) => {
      const id = ++requestId.current
      try {
        const data = await api(`/jobs/open${tradeParam}`)
        if (id !== requestId.current) return
        setJobs(data)
        setError('')
      } catch {
        if (id !== requestId.current) return
        setError("We couldn't load open jobs. Try again.")
      } finally {
        if (id === requestId.current && !silent) setLoading(false)
      }
    },
    [tradeParam]
  )

  useEffect(() => {
    let cancelled = false
    api(`/jobs/open${tradeParam}`)
      .then((data) => {
        if (cancelled) return
        setJobs(data)
        setError('')
      })
      .catch(() => {
        if (!cancelled) setError("We couldn't load open jobs. Try again.")
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [tradeParam])

  function changeFilter(next) {
    if (next === filter) return
    setLoading(true)
    setFilter(next)
  }

  function refresh() {
    setLoading(true)
    load()
  }

  usePolling(() => load({ silent: true }), 30000)

  const selectedTrade = TRADES.some((t) => t.value === filter) ? filter : ''
  const noJobsSuffix = !matching
    ? ''
    : filter === 'MINE'
      ? ' in your trades'
      : ' for this trade'

  return (
    <section className="space-y-4">
      <PageHeader
        eyebrow="Marketplace"
        title="Open jobs"
        description="Customer jobs waiting for a tradesperson. Accept one or send a quote."
        actions={
          <Button
            type="button"
            variant="secondary"
            onClick={refresh}
            aria-busy={loading}
            className="shrink-0"
          >
            <RefreshCw className="size-5" aria-hidden="true" />
            Refresh
          </Button>
        }
      />

      <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Filter open jobs">
        <div className="inline-flex gap-1 rounded-full border border-line bg-surface-soft/60 p-1">
          {OPEN_JOB_FILTERS.map((item) => (
            <Button
              key={item.value}
              type="button"
              variant={filter === item.value ? 'primary' : 'ghost'}
              aria-pressed={filter === item.value}
              disabled={item.value === 'MINE' && !hasTrades}
              onClick={() => changeFilter(item.value)}
              className="min-h-12 rounded-full px-4 text-sm"
            >
              {item.value === 'MINE' && profileTrades.length > 1 ? 'My trades' : item.label}
            </Button>
          ))}
        </div>
        <div className="w-full sm:w-56">
          <Select
            aria-label="Filter by a specific trade"
            value={selectedTrade}
            onChange={(e) => changeFilter(e.target.value || 'ALL')}
          >
            <option value="">All trades</option>
            {TRADES.map((t) => (
              <option key={t.value} value={t.value}>
                {t.label}
              </option>
            ))}
          </Select>
        </div>
      </div>

      {!hasTrades && (
        <Alert tone="info">Add your trades in Profile to use the My trades filter.</Alert>
      )}
      {error && <Alert>{error}</Alert>}

      {loading ? (
        <SkeletonList label="Loading open jobs" count={2}>
          <JobCardSkeleton />
        </SkeletonList>
      ) : jobs.length === 0 ? (
        <Card className="space-y-3 text-center">
          <h3 className="text-base font-semibold">No open jobs{noJobsSuffix} yet</h3>
          <p className="text-sm text-ink-muted">
            New jobs from customers appear here as soon as they are posted.
          </p>
          <Button type="button" variant="secondary" onClick={refresh}>
            Check again
          </Button>
        </Card>
      ) : (
        <ul className="space-y-3 lg:grid lg:grid-cols-2 lg:items-start lg:gap-4 lg:space-y-0">
          {jobs.map((job) => (
            <li key={job.id} className="min-w-0">
              <OpenJobCard
                job={job}
                profileTrades={profileTrades}
                quoteTemplates={quoteTemplates}
                onClaimed={onClaimed}
                className="h-full"
              />
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
