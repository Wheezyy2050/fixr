import { MapPin } from 'lucide-react'
import { useGeolocation } from './hooks'
import { Alert, Button } from './ui'

/* Optional "use my location" with a plain reason up front and a typed fallback. */
export default function LocationControl({
  purpose,
  coords,
  onChange,
  doneText = 'Location added (about 1 km accuracy)',
}) {
  const { status, request } = useGeolocation()

  async function use() {
    const found = await request()
    if (found) onChange(found)
  }

  return (
    <div className="space-y-2">
      <p className="text-sm text-ink-muted">{purpose}</p>

      {coords ? (
        <div className="flex items-center justify-between gap-3 rounded-md border border-control bg-surface p-2 pl-4">
          <span className="flex min-w-0 items-center gap-2 text-sm">
            <MapPin className="size-5 shrink-0 text-ink-muted" aria-hidden="true" />
            {doneText}
          </span>
          <Button type="button" variant="secondary" onClick={() => onChange(null)}>
            Remove
          </Button>
        </div>
      ) : (
        <Button
          type="button"
          variant="outline"
          className="w-full"
          aria-busy={status === 'asking'}
          onClick={use}
        >
          <MapPin className="size-5" aria-hidden="true" />
          {status === 'asking' ? 'Finding you...' : 'Use my current location'}
        </Button>
      )}

      {status === 'denied' && (
        <Alert tone="info">
          Location is off for this site. Type your suburb instead, or allow location in your
          browser settings.
        </Alert>
      )}
      {status === 'error' && <Alert>We couldn't find your location. Type your suburb instead.</Alert>}
      {status === 'unsupported' && (
        <Alert tone="info">This browser can't share your location. Type your suburb instead.</Alert>
      )}
    </div>
  )
}
