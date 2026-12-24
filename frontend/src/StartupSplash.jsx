import { useEffect, useState } from 'react'
import BrandMark from './BrandMark'

const prefersReducedMotion = () =>
  typeof window !== 'undefined' &&
  window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

/*
 * Fast, minimal startup card shown before login. A fixed overlay, so the auth
 * screen is already painted underneath and the fade reveals it without a flash.
 * Skippable, replayable via ?intro=1, and once per tab session (see intro.js).
 */
export default function StartupSplash({ onDone }) {
  const [leaving, setLeaving] = useState(false)
  const reduced = prefersReducedMotion()

  useEffect(() => {
    const timer = setTimeout(() => setLeaving(true), reduced ? 300 : 700)
    return () => clearTimeout(timer)
  }, [reduced])

  useEffect(() => {
    if (!leaving) return undefined
    const timer = setTimeout(onDone, reduced ? 80 : 150)
    return () => clearTimeout(timer)
  }, [leaving, onDone, reduced])

  return (
    <div
      className={`fixed inset-0 z-[60] flex flex-col items-center justify-center overflow-hidden bg-canvas text-ink transition-opacity duration-200 ${
        leaving ? 'pointer-events-none opacity-0' : 'opacity-100'
      }`}
    >
      <p role="status" className="sr-only">
        Starting Fixr
      </p>

      <div className="flex flex-col items-center motion-safe:slide-up-fade">
        <BrandMark className="size-12 text-ink" />
        <p className="mt-4 text-base font-semibold tracking-tight">
          Fixr<span className="text-accent">.</span>
        </p>
      </div>

      <button
        type="button"
        onClick={() => setLeaving(true)}
        className="absolute right-6 bottom-[max(1.5rem,env(safe-area-inset-bottom))] inline-flex min-h-12 items-center rounded-sm border border-control px-3 text-sm font-medium text-ink-muted transition-colors duration-200 hover:bg-surface-soft hover:text-ink"
      >
        Skip
      </button>

      <div aria-hidden="true" className="absolute inset-x-0 bottom-0 h-[2px] bg-surface">
        <div
          className={`h-full origin-left bg-accent ${
            reduced ? 'w-full' : 'w-full motion-safe:animate-progress'
          }`}
        />
      </div>
    </div>
  )
}
