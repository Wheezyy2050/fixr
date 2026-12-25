import { useCallback, useEffect, useRef, useState } from 'react'
import { RefreshCw } from 'lucide-react'
import { api } from './api'
import { tradeLabel } from './constants'
import { usePolling } from './hooks'
import OpenJobCard from './OpenJobCard'
import { JobCardSkeleton, SkeletonList } from './Skeletons'
import { Alert, Button, Card, PageHeader, Select } from './ui'

/*
 * Provider-side board of unassigned customer jobs. The backend already
 * restricts results strictly to this provider's registered trades (never
 * other trades, not even with ALL or no filter), so nothing here leaks
 * cross-trade. Taking a job creates a booking, so the accepted/claimed job
 * then lives in the Requests tab.
 */
export default function OpenJobs({ profileTrades = [], quoteTemplates = [], onClaimed }) {
  const [filter, setFilter] = useState(profileTrades.length > 0 ? profileTrades[0] : '')
  const [jobs, setJobs] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const requestId = useRef(0)

  const hasTrades = profileTrades.length > 0
  const multiTrade = profileTrades.length > 1
  const singleTrade = profileTrades.length === 1
  const selectedTrade = filter || (singleTrade ? profileTrades[0] : '')

  const queryFor = (nextFilter) => {
    const values = nextFilter === '' || !hasTrades ? [] : [nextFilter]
    const params = new URLSearchParams()
    values.forEach((value) => params.append('trade', value))
    const query = params.toString()
    return query ? `?${query}` : ''
  }
  const tradeParam = queryFor(filter)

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

  const noJobsSuffix = singleTrade
    ? ` ${tradeLabel(profileTrades[0])} jobs`
    : selectedTrade
      ? ` ${tradeLabel(selectedTrade)} jobs`
      : ''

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

      {singleTrade ? (
        <p className="text-sm text-ink-muted">
          Open {tradeLabel(profileTrades[0])} jobs
        </p>
      ) : multiTrade && (
        <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Filter open jobs">
          <span className="text-xs text-ink-muted">Show</span>
          <Select
            aria-label="Filter by one of your trades"
            value={selectedTrade}
            onChange={(e) => changeFilter(e.target.value || profileTrades[0])}
            className="w-48"
          >
            {profileTrades.map((trade) => (
              <option key={trade} value={trade}>
                {tradeLabel(trade)}
              </option>
            ))}
          </Select>
        </div>
      )}

      {!hasTrades && (
        <Alert tone="info">Add your trades in Profile to see open jobs.</Alert>
      )}
      {error && <Alert>{error}</Alert>}

      {loading ? (
        <SkeletonList label="Loading open jobs" count={2}>
          <JobCardSkeleton />
        </SkeletonList>
      ) : jobs.length === 0 ? (
        <Card className="space-y-3 text-center">
          <h3 className="text-base font-semibold">No open{noJobsSuffix} yet</h3>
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
