/* Shared quote helpers for the provider request and open-jobs views. */

export const EMPTY_QUOTE = {
  callOutFee: '',
  labor: '',
  parts: '',
  eta: '',
  includedItems: [],
  excludedItems: [],
  estimatedDurationMinutes: '',
}

export const amount = (value) => {
  const n = Number(value)
  return Number.isFinite(n) ? n : 0
}

export const quoteTotal = (quote) =>
  amount(quote.callOutFee) + amount(quote.labor) + amount(quote.parts)

export const rands = (value) =>
  `R${amount(value).toLocaleString('en-ZA', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
