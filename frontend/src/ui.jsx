import { useId } from 'react'
import {
  ChevronDown,
  CircleAlert,
  CircleCheck,
  Info,
  LoaderCircle,
} from 'lucide-react'

const VARIANTS = {
  primary: 'bg-ink text-white hover:bg-ink/90 active:translate-y-px',
  accent:
    'bg-accent text-white hover:bg-accent-hover active:translate-y-px',
  secondary:
    'border border-line bg-surface text-ink hover:border-ink hover:bg-surface-soft active:translate-y-px',
  outline:
    'border border-accent bg-surface text-accent hover:border-accent/80 hover:bg-accent-soft active:translate-y-px',
  danger:
    'border border-red-200 bg-red-50 text-red-800 hover:border-red-300 hover:bg-red-100 active:translate-y-px',
  ghost: 'text-ink-muted hover:bg-surface hover:text-ink',
  link: 'text-accent underline-offset-4 hover:underline',
}

export function Button({ variant = 'primary', className = '', ...props }) {
  return (
    <button
      className={`inline-flex min-h-12 items-center justify-center gap-2 rounded-md px-4 text-base font-medium tracking-tight transition-colors duration-200 ease-out disabled:cursor-not-allowed disabled:opacity-60 ${VARIANTS[variant]} ${className}`}
      {...props}
    />
  )
}

export function Spinner({ className = 'size-5' }) {
  return <LoaderCircle className={`${className} animate-spin`} aria-hidden="true" />
}

/* Square 48px touch target. Tooltip on hover and keyboard focus. */
export function IconButton({
  label,
  ghost = false,
  wrapperClassName = '',
  className = '',
  children,
  ...props
}) {
  const tipId = useId()
  return (
    <span className={`group inline-flex ${wrapperClassName || 'relative'}`}>
      <button
        type="button"
        aria-label={label}
        aria-describedby={tipId}
        className={`inline-flex size-12 items-center justify-center rounded-md border text-ink transition-colors duration-200 hover:bg-surface-soft ${ghost ? 'border-transparent bg-transparent' : 'border-control bg-surface'} ${className}`}
        {...props}
      >
        {children}
      </button>
      <span
        id={tipId}
        role="tooltip"
        className="pointer-events-none absolute right-0 top-full z-[100] mt-2 hidden whitespace-nowrap rounded-md border border-control bg-surface px-3 py-1.5 text-xs font-medium text-ink group-hover:block group-has-[:focus-visible]:block"
      >
        {label}
      </span>
    </span>
  )
}

const control =
  'w-full min-h-12 rounded-md border border-control bg-surface px-4 py-3 text-base text-ink transition-[border-color,box-shadow] duration-200 placeholder:text-ink-muted/70 hover:border-ink/60 focus:border-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/25'

export function Field({ label, hint, children }) {
  return (
    <label className="block">
      <span className="mb-1.5 flex items-center gap-1.5 text-sm font-medium text-ink">
        {label}
      </span>
      {children}
      {hint && <span className="mt-1.5 block text-sm text-ink-muted">{hint}</span>}
    </label>
  )
}

export const Input = ({ className = '', ...props }) => (
  <input className={`${control} ${className}`} {...props} />
)

/* Every select shares the same custom chevron and right padding. */
export const Select = ({ className = '', children, ...props }) => (
  <span className="relative block">
    <select className={`${control} appearance-none pe-12 ${className}`} {...props}>
      {children}
    </select>
    <ChevronDown
      className="pointer-events-none absolute end-3 top-1/2 size-5 -translate-y-1/2 text-ink-muted"
      aria-hidden="true"
    />
  </span>
)

export const Textarea = ({ className = '', ...props }) => (
  <textarea className={`${control} ${className}`} {...props} />
)

export function Card({ className = '', ...props }) {
  return (
    <div className={`rounded-md border border-line bg-surface p-4 ${className}`} {...props} />
  )
}

export function PageHeader({ eyebrow, title, description, actions, className = '' }) {
  return (
    <div className={`flex flex-wrap items-start justify-between gap-3 ${className}`}>
      <div className="min-w-0 space-y-1">
        {eyebrow && (
          <p className="text-[11px] font-medium tracking-[0.08em] text-ink-muted">
            {eyebrow}
          </p>
        )}
        <h2 className="text-xl font-semibold tracking-tight">{title}</h2>
        {description && <p className="max-w-2xl text-sm leading-6 text-ink-muted">{description}</p>}
      </div>
      {actions && <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div>}
    </div>
  )
}

/* Calm status text: a bold word and a short plain-language line. */
export function StatusText({ label, detail }) {
  return (
    <span className="text-sm">
      <span className="font-medium text-ink">{label}</span>
      {detail && <span className="text-ink-muted"> &middot; {detail}</span>}
    </span>
  )
}

/* Quiet green dot: strictly an actionable indicator, never a decorative badge. */
export function ActionDot({ count = null, muted = false, className = '' }) {
  const hasCount = count != null && count > 0
  return (
    <span aria-label={hasCount ? `${count} needing action` : undefined} className={`inline-flex shrink-0 ${className}`}>
      <span aria-hidden="true" className="relative flex size-2 shrink-0">
        <span
          className={`relative size-2 rounded-full ${
            muted ? 'bg-line' : 'bg-signal ring-1 ring-signal/20'
          }`}
        />
      </span>
      {hasCount && <span className="sr-only">{count} needing action</span>}
    </span>
  )
}

/* Segmented control used for auth modes, trade pick modes and availability.
 * `compact` shrinks it to its content (still 48px tall for touch). */
export function SegmentedControl({
  label,
  options,
  value,
  onChange,
  compact = false,
  className = '',
}) {
  return (
    <div
      role="group"
      aria-label={label}
      className={`inline-flex gap-1 rounded-md border border-line bg-surface p-1 ${compact ? 'w-auto' : 'w-full'} ${className}`}
    >
      {options.map((option) => {
        const active = option.value === value
        const Icon = option.Icon
        return (
          <button
            key={option.value}
            type="button"
            aria-pressed={active}
            onClick={() => onChange(option.value)}
            className={`inline-flex min-h-12 min-w-0 items-center justify-center gap-2 rounded-sm px-3 text-sm font-medium transition-colors duration-200 ${compact ? 'flex-none' : 'flex-1'} ${
              active
                ? 'bg-ink text-white shadow-sm'
                : 'text-ink-muted hover:bg-surface-soft hover:text-ink'
            }`}
          >
            {Icon && <Icon className="size-4 shrink-0" aria-hidden="true" />}
            <span className="truncate">{option.label}</span>
          </button>
        )
      })}
    </div>
  )
}

/* Quiet horizontal stat strip. Phones wrap it into a small grid; from sm up it
 * is one row of equal columns separated by subtle vertical hairlines. */
export function StatStrip({ items, className = '' }) {
  return (
    <div
      className={`grid grid-cols-3 gap-x-3 gap-y-3 border-y border-line py-3 sm:flex sm:items-center sm:gap-0 sm:divide-x sm:divide-line ${className}`}
    >
      {items.map(({ label, value }, i) => (
        <div key={i} className="min-w-0 sm:flex-1 sm:px-3 sm:first:pl-0">
          <p className="truncate text-xs text-ink-muted">{label}</p>
          <p className="mt-0.5 truncate text-sm font-semibold tabular-nums text-ink">{value}</p>
        </div>
      ))}
    </div>
  )
}

const TONES = {
  error: {
    box: 'border-red-200 bg-red-50 text-red-900',
    Icon: CircleAlert,
  },
  success: {
    box: 'border-line bg-surface-soft text-ink',
    Icon: CircleCheck,
  },
  info: {
    box: 'border-line bg-surface-soft text-ink',
    Icon: Info,
  },
}

export function Alert({ tone = 'error', children }) {
  const { box, Icon } = TONES[tone]
  return (
    <div
      role={tone === 'error' ? 'alert' : 'status'}
      className={`flex items-start gap-3 rounded-md border px-4 py-3 text-sm fade-in ${box}`}
    >
      <Icon className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      <p className="min-w-0">{children}</p>
    </div>
  )
}
