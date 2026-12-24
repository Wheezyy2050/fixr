/* Shared constants and labels for the quote scope UI. */

export const MAX_SCOPE_ITEMS = 15
export const MAX_SCOPE_ITEM_LENGTH = 120

/* One integer per option keeps the API simple; the label carries the range. */
export const DURATION_OPTIONS = [
  { value: 30, label: 'Up to 30 mins' },
  { value: 60, label: '30\u201360 mins' },
  { value: 90, label: '60\u201390 mins' },
  { value: 180, label: '2\u20133 hrs' },
  { value: 240, label: 'Half day' },
  { value: 480, label: 'Full day' },
]

export function durationLabel(minutes) {
  if (minutes == null || minutes === '') return ''
  const value = Number(minutes)
  if (!Number.isFinite(value)) return ''
  const match = DURATION_OPTIONS.find((option) => option.value === value)
  if (match) return match.label
  if (value < 60) return `${value} mins`
  const hours = Math.round((value / 60) * 10) / 10
  return `${hours} ${hours === 1 ? 'hr' : 'hrs'}`
}
