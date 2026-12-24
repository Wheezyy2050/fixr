export const TRADES = [
  { value: 'PLUMBER', label: 'Plumber' },
  { value: 'ELECTRICIAN', label: 'Electrician' },
  { value: 'CARPENTER', label: 'Carpenter' },
  { value: 'PAINTER', label: 'Painter' },
  { value: 'MECHANIC', label: 'Mechanic' },
  { value: 'HANDYMAN', label: 'Handyman' },
  { value: 'CLEANER', label: 'Cleaner' },
  { value: 'LOCKSMITH', label: 'Locksmith' },
  { value: 'GARDENER', label: 'Gardener' },
]

export const tradeLabel = (value) =>
  TRADES.find((t) => t.value === value)?.label ?? value

/* A provider's trades, primary first. Falls back to the legacy single trade. */
export function providerTrades(provider) {
  const listed = Array.isArray(provider?.trades) ? provider.trades : []
  const all = listed.length > 0 ? listed : provider?.trade ? [provider.trade] : []
  return [...new Set(all.filter(Boolean))]
}

export function tradesLabel(provider) {
  return providerTrades(provider).map(tradeLabel).join(', ')
}

export const EMPTY_JOB = {
  trade: '',
  title: '',
  description: '',
  area: '',
  streetAddress: '',
  latitude: null,
  longitude: null,
}

export const RADII = [5, 10, 20, 30, 50]

/* Chips at the top of the provider open-jobs board. */
export const OPEN_JOB_FILTERS = [
  { value: 'ALL', label: 'All trades' },
  { value: 'MINE', label: 'My trade' },
]
