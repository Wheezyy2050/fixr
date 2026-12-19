export const TRADES = [
  { value: 'PLUMBER', label: 'Plumber' },
  { value: 'ELECTRICIAN', label: 'Electrician' },
  { value: 'CARPENTER', label: 'Carpenter' },
  { value: 'PAINTER', label: 'Painter' },
  { value: 'MECHANIC', label: 'Mechanic' },
]

export const tradeLabel = (value) =>
  TRADES.find((t) => t.value === value)?.label ?? value
