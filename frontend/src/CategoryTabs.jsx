import { useRef } from 'react'
import { LayoutGrid } from 'lucide-react'
import { TRADES } from './constants'
import { tradeMeta } from './tradeMeta'

const CATEGORIES = [
  { value: '', label: 'All', Icon: LayoutGrid },
  ...TRADES.map((trade) => ({
    ...trade,
    Icon: tradeMeta(trade.value).Icon,
  })),
]

/* Quick-pick trade tabs. Arrow keys, Home, and End move between tabs. */
export default function CategoryTabs({ value, onChange, panelId }) {
  const refs = useRef([])

  function onKeyDown(e, index) {
    const last = CATEGORIES.length - 1
    let next = null
    if (e.key === 'ArrowRight') next = index === last ? 0 : index + 1
    if (e.key === 'ArrowLeft') next = index === 0 ? last : index - 1
    if (e.key === 'Home') next = 0
    if (e.key === 'End') next = last
    if (next === null) return

    e.preventDefault()
    onChange(CATEGORIES[next].value)
    refs.current[next]?.focus()
  }

  return (
    <div
      role="tablist"
      aria-label="Trade"
      className="-mx-4 flex snap-x flex-nowrap gap-2 overflow-x-auto px-4 py-1 md:mx-0 md:flex-wrap md:overflow-visible md:px-0"
    >
      {CATEGORIES.map((c, i) => {
        const active = c.value === value
        return (
          <button
            key={c.value || 'all'}
            ref={(el) => {
              refs.current[i] = el
            }}
            id={`trade-tab-${c.value || 'all'}`}
            type="button"
            role="tab"
            aria-selected={active}
            aria-controls={panelId}
            tabIndex={active ? 0 : -1}
            onClick={() => onChange(c.value)}
            onKeyDown={(e) => onKeyDown(e, i)}
            className={`trade-card inline-flex min-h-12 shrink-0 snap-start items-center gap-2 rounded-md border px-4 text-sm font-medium transition-colors duration-150 ${
              active
                ? 'border-accent bg-accent text-white'
                : 'border-control bg-surface text-ink hover:bg-canvas'
            }`}
          >
            <span className={`trade-icon-badge size-7 ${c.value ? `trade-${c.value.toLowerCase()}` : ''}`}>
              <c.Icon className="trade-icon size-5" aria-hidden="true" />
            </span>
            {c.label}
          </button>
        )
      })}
    </div>
  )
}