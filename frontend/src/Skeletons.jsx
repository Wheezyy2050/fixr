export function SkeletonBlock({ className = '' }) {
  return (
    <div
      aria-hidden="true"
      className={`rounded-md bg-line/70 motion-safe:animate-pulse ${className}`}
    />
  )
}

/* One status region for a whole loading area, so screen readers announce it once. */
export function LoadingRegion({ label, className = '', children }) {
  return (
    <div role="status" aria-label={label} aria-busy="true" className={className}>
      {children}
    </div>
  )
}

export function SkeletonList({ label, count = 3, children }) {
  return (
    <LoadingRegion label={label} className="space-y-3">
      {Array.from({ length: count }, (_, i) => (
        <div key={i}>{children}</div>
      ))}
    </LoadingRegion>
  )
}

const card = 'rounded-md border border-line bg-surface p-4 md:p-6'

export function JobCardSkeleton() {
  return (
    <div className={`${card} space-y-2`} aria-hidden="true">
      <SkeletonBlock className="h-5 w-2/3" />
      <SkeletonBlock className="h-4 w-5/6" />
      <SkeletonBlock className="h-4 w-1/2" />
      <SkeletonBlock className="mt-1 h-4 w-full" />
    </div>
  )
}

export function ProviderCardSkeleton() {
  return (
    <div className="flex items-start justify-between gap-3 p-4 md:px-6" aria-hidden="true">
      <div className="min-w-0 flex-1 space-y-2">
        <SkeletonBlock className="h-5 w-40" />
        <SkeletonBlock className="h-4 w-2/3" />
        <SkeletonBlock className="h-4 w-full" />
      </div>
      <SkeletonBlock className="h-12 w-20 shrink-0" />
    </div>
  )
}

export function ChatThreadSkeleton() {
  return (
    <div className="space-y-3" aria-hidden="true">
      <SkeletonBlock className="h-12 w-2/3" />
      <SkeletonBlock className="ml-auto h-12 w-1/2" />
      <SkeletonBlock className="h-16 w-3/4" />
      <SkeletonBlock className="ml-auto h-12 w-2/3" />
    </div>
  )
}

export function PageHeaderSkeleton() {
  return (
    <div className="space-y-2" aria-hidden="true">
      <SkeletonBlock className="h-8 w-48" />
      <SkeletonBlock className="h-4 w-64 max-w-full" />
    </div>
  )
}

export function LocationSkeleton() {
  return <SkeletonBlock className="h-12 w-full" />
}
