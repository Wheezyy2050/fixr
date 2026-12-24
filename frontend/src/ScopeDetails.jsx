import { useState } from 'react'
import { Check, Clock, Minus, Plus, X } from 'lucide-react'
import { DURATION_OPTIONS, MAX_SCOPE_ITEMS, MAX_SCOPE_ITEM_LENGTH, durationLabel } from './scope'
import { Button, Field, Input, Select } from './ui'

/*
 * Shared "What's included / What's NOT included" + rough duration pieces.
 * A quote stores newline-separated items; the API sends them back as arrays.
 */

/* Rough duration beside a job or quote title. Tabular numerals keep widths steady. */
export function DurationPill({ minutes, className = '' }) {
  if (minutes == null || minutes === '') return null
  return (
    <span
      className={`inline-flex shrink-0 items-center gap-1 rounded-full border border-line bg-surface px-2.5 py-0.5 text-[11px] font-medium tabular-nums text-ink-muted ${className}`}
    >
      <Clock className="size-3.5" aria-hidden="true" />
      {'\u2248'} {durationLabel(minutes)}
    </span>
  )
}

function ScopeTab({ active, onClick, icon: Icon, short, full, count }) {
  return (
    <button
      type="button"
      role="tab"
      aria-selected={active}
      onClick={onClick}
      className={`inline-flex min-h-12 min-w-0 flex-1 items-center justify-center gap-1.5 rounded-sm px-2 text-sm font-medium transition-colors duration-200 ${
        active ? 'bg-ink text-white' : 'text-ink-muted hover:bg-surface-soft hover:text-ink'
      }`}
    >
      <Icon className="size-4 shrink-0" aria-hidden="true" />
      <span className="truncate">
        <span className="sm:hidden">{short}</span>
        <span className="hidden sm:inline">{full}</span>
      </span>
      <span className={`tabular-nums text-xs ${active ? 'text-white/70' : 'text-ink-muted'}`}>
        {count}
      </span>
    </button>
  )
}

/*
 * Read-only two-tab scope. Legacy quotes with no items get a neutral note
 * instead of invented promises.
 */
export function ScopeSummary({ included = [], excluded = [], className = '' }) {
  const hasIncluded = included.length > 0
  const hasExcluded = excluded.length > 0
  const [tab, setTab] = useState(hasIncluded ? 'included' : 'excluded')

  if (!hasIncluded && !hasExcluded) {
    return (
      <p className={`text-sm text-ink-muted ${className}`}>
        Scope details weren't itemized on this quote.
      </p>
    )
  }

  const showingIncluded = tab === 'included'
  const items = showingIncluded ? included : excluded
  const Icon = showingIncluded ? Check : Minus

  return (
    <div className={`space-y-2 ${className}`}>
      <div
        role="tablist"
        aria-label="Quote scope"
        className="flex gap-1 rounded-md border border-line bg-surface p-1"
      >
        <ScopeTab
          active={showingIncluded}
          onClick={() => setTab('included')}
          icon={Check}
          short="Included"
          full="What's included"
          count={included.length}
        />
        <ScopeTab
          active={!showingIncluded}
          onClick={() => setTab('excluded')}
          icon={Minus}
          short="Not included"
          full="What's NOT included"
          count={excluded.length}
        />
      </div>
      {items.length === 0 ? (
        <p className="text-sm text-ink-muted">Nothing listed under this heading.</p>
      ) : (
        <ul className="space-y-1.5">
          {items.map((item, index) => (
            <li key={`${item}-${index}`} className="flex items-start gap-2 text-sm leading-6">
              <Icon
                className={`mt-1 size-4 shrink-0 ${showingIncluded ? 'text-accent' : 'text-ink-muted'}`}
                aria-hidden="true"
              />
              <span className="min-w-0 break-words">{item}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function LineItemEditor({ label, hint, icon: Icon, items = [], onChange }) {
  const [draft, setDraft] = useState('')
  const list = items ?? []
  const full = list.length >= MAX_SCOPE_ITEMS

  function add() {
    const item = draft.trim().slice(0, MAX_SCOPE_ITEM_LENGTH)
    if (!item || full) return
    onChange([...list, item])
    setDraft('')
  }

  return (
    <div className="space-y-2">
      <div className="flex items-baseline justify-between gap-2">
        <p className="text-sm font-medium text-ink">{label}</p>
        <span className="text-[11px] tabular-nums text-ink-muted">
          {list.length}/{MAX_SCOPE_ITEMS}
        </span>
      </div>

      {list.length > 0 && (
        <ul className="space-y-1.5">
          {list.map((item, index) => (
            <li
              key={`${item}-${index}`}
              className="flex items-start justify-between gap-2 rounded-md border border-line bg-surface px-3 py-1"
            >
              <span className="flex min-w-0 items-start gap-2 py-2 text-sm leading-6">
                <Icon className="mt-1 size-4 shrink-0 text-ink-muted" aria-hidden="true" />
                <span className="min-w-0 break-words">{item}</span>
              </span>
              <button
                type="button"
                onClick={() => onChange(list.filter((_, i) => i !== index))}
                aria-label={`Remove ${item}`}
                className="flex size-12 shrink-0 items-center justify-center rounded-md text-ink-muted transition-colors duration-150 hover:bg-surface-soft hover:text-ink"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </li>
          ))}
        </ul>
      )}

      {!full && (
        <div className="flex items-stretch gap-2">
          <Input
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            maxLength={MAX_SCOPE_ITEM_LENGTH}
            placeholder={hint}
            aria-label={`Add an item to ${label}`}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault()
                add()
              }
            }}
          />
          <Button
            type="button"
            variant="secondary"
            onClick={add}
            disabled={!draft.trim()}
            aria-label={`Add to ${label}`}
            className="shrink-0 px-3"
          >
            <Plus className="size-5" aria-hidden="true" />
          </Button>
        </div>
      )}
    </div>
  )
}

/* The optional scope inputs on a quote form. */
export function ScopeFields({ value, onChange }) {
  return (
    <div className="space-y-3">
      <LineItemEditor
        label="What's included"
        hint="e.g. Call-out fee"
        icon={Check}
        items={value.includedItems ?? []}
        onChange={(items) => onChange({ ...value, includedItems: items })}
      />
      <LineItemEditor
        label="What's NOT included"
        hint="e.g. Replacement parts"
        icon={Minus}
        items={value.excludedItems ?? []}
        onChange={(items) => onChange({ ...value, excludedItems: items })}
      />
      <Field label="Rough duration (optional)">
        <Select
          value={value.estimatedDurationMinutes ?? ''}
          onChange={(e) => onChange({ ...value, estimatedDurationMinutes: e.target.value })}
        >
          <option value="">Not sure yet</option>
          {DURATION_OPTIONS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </Select>
      </Field>
    </div>
  )
}
