import { useId } from 'react'
import { BadgeCheck, CircleAlert, CircleCheck, Info } from 'lucide-react'

const VARIANTS = {
  primary: 'bg-accent text-white hover:bg-accent-hover',
  secondary: 'border border-line-strong bg-surface text-ink hover:bg-canvas',
  danger: 'border border-line-strong bg-surface text-red-700 hover:bg-red-50',
  link: 'text-accent hover:underline',
}

export function Button({ variant = 'primary', className = '', ...props }) {
  return (
    <button
      className={`inline-flex min-h-12 items-center justify-center gap-2 rounded-ui px-5 text-base font-medium transition-colors duration-150 disabled:cursor-not-allowed disabled:opacity-60 ${VARIANTS[variant]} ${className}`}
      {...props}
    />
  )
}

/* Square icon button. The tooltip opens on hover and on keyboard focus. */
export function IconButton({ label, children, className = '', ...props }) {
  const tipId = useId()
  return (
    <span className="group relative inline-flex">
      <button
        type="button"
        aria-label={label}
        aria-describedby={tipId}
        className={`inline-flex size-11 items-center justify-center rounded-ui border border-line bg-surface text-ink transition-colors duration-150 hover:border-line-strong hover:bg-canvas ${className}`}
        {...props}
      >
        {children}
      </button>
      <span
        id={tipId}
        role="tooltip"
        className="pointer-events-none absolute right-0 top-full z-[100] mt-2 hidden whitespace-nowrap rounded-small border border-line bg-surface px-2.5 py-1.5 text-xs font-medium text-ink shadow-l2 group-hover:block group-has-[:focus-visible]:block"
      >
        {label}
      </span>
    </span>
  )
}

const control =
  'w-full min-h-12 rounded-ui border border-line-strong bg-surface px-4 py-3 text-base text-ink placeholder:text-ink-muted'

export function Field({ label, children }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-sm font-medium text-ink">{label}</span>
      {children}
    </label>
  )
}

export const Input = (props) => <input className={control} {...props} />
export const Select = (props) => <select className={control} {...props} />
export const Textarea = (props) => <textarea className={control} {...props} />

export function Card({ className = '', ...props }) {
  return (
    <div
      className={`rounded-ui border border-line bg-surface p-4 shadow-l1 ${className}`}
      {...props}
    />
  )
}

const STATUS = {
  OPEN: ['bg-emerald-600', 'Open'],
  BOOKED: ['bg-sky-600', 'Booked'],
  COMPLETED: ['bg-slate-500', 'Completed'],
  CANCELLED: ['bg-red-600', 'Cancelled'],
  PENDING: ['bg-amber-500', 'Pending'],
  ACCEPTED: ['bg-emerald-600', 'Accepted'],
  DECLINED: ['bg-red-600', 'Declined'],
}

export function StatusLabel({ status }) {
  const [dot, text] = STATUS[status] ?? ['bg-slate-500', status]
  return (
    <span className="inline-flex shrink-0 items-center gap-1.5 text-sm text-ink-muted">
      <span className={`size-2 rounded-full ${dot}`} aria-hidden="true" />
      {text}
    </span>
  )
}

export function VerifiedMark() {
  return (
    <span className="inline-flex items-center gap-1 text-sm font-medium text-emerald-700">
      <BadgeCheck className="size-4" aria-hidden="true" />
      Verified
    </span>
  )
}

const TONES = {
  error: { box: 'border-red-200 bg-red-50 text-red-900', Icon: CircleAlert },
  success: { box: 'border-emerald-200 bg-emerald-50 text-emerald-900', Icon: CircleCheck },
  info: { box: 'border-line bg-surface text-ink', Icon: Info },
}

export function Alert({ tone = 'error', children }) {
  const { box, Icon } = TONES[tone]
  return (
    <div
      role={tone === 'error' ? 'alert' : 'status'}
      className={`flex items-start gap-3 rounded-ui border px-4 py-3 text-sm ${box}`}
    >
      <Icon className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      <p>{children}</p>
    </div>
  )
}

export function BottomNav({ items, active, onChange }) {
  return (
    <nav
      aria-label="Main"
      className="fixed inset-x-0 bottom-0 z-10 border-t border-line bg-surface pb-[env(safe-area-inset-bottom)]"
    >
      <div className="mx-auto flex max-w-lg">
        {items.map(({ id, label, Icon, count }) => {
          const isActive = active === id
          return (
            <button
              key={id}
              type="button"
              onClick={() => onChange(id)}
              aria-current={isActive ? 'page' : undefined}
              className={`flex min-h-14 flex-1 flex-col items-center justify-center gap-1 text-xs transition-colors duration-150 ${
                isActive ? 'font-semibold text-accent' : 'font-medium text-ink-muted'
              }`}
            >
              <Icon className="size-6" strokeWidth={isActive ? 2.25 : 1.75} aria-hidden="true" />
              {count > 0 ? `${label} (${count})` : label}
            </button>
          )
        })}
      </div>
    </nav>
  )
}