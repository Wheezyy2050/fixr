export function formatDate(value) {
  return new Date(value).toLocaleDateString('en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

export function postedText(value) {
  return `Posted ${formatDate(value)}`
}

export function formatDateTime(value) {
  return new Date(value).toLocaleString('en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

export function formatTime(value) {
  return new Date(value).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })
}

/* "blocked drain" becomes "Blocked drain" */
export function sentenceCase(text = '') {
  const t = text.trim()
  return t ? t.charAt(0).toUpperCase() + t.slice(1) : t
}

/* "midrand, gauteng" becomes "Midrand, Gauteng" */
export function titleCase(text = '') {
  return text
    .trim()
    .split(/\s+/)
    .map((w) => (w ? w.charAt(0).toUpperCase() + w.slice(1) : w))
    .join(' ')
}

export const JOB_STATUS = {
  OPEN: ['Open', 'Waiting for a tradesperson to accept.'],
  QUOTED: ['Quoted', 'A tradesperson has sent a quote.'],
  BOOKED: ['Booked', 'A tradesperson has accepted your job.'],
  ON_THE_WAY: ['On the way', 'The tradesperson is travelling to you.'],
  IN_PROGRESS: ['In progress', 'The tradesperson is working on your job.'],
  COMPLETED: ['Completed', 'Job finished.'],
  CANCELLED: ['Cancelled', 'This job was cancelled.'],
  DISPUTED: ['Disputed', 'This job is being reviewed.'],
}

/* How a provider sees a request. */
export const BOOKING_STATUS = {
  PENDING: ['Pending', 'Waiting for your answer.'],
  QUOTED: ['Quote sent', 'Waiting for the customer to accept.'],
  ACCEPTED: ['Accepted', 'You accepted this job.'],
  DECLINED: ['Declined', 'You declined this job.'],
  CANCELLED: ['Cancelled', 'This booking was cancelled.'],
  DISPUTED: ['Disputed', 'The customer raised a dispute.'],
}

/* How a customer sees the same request. */
export const CUSTOMER_BOOKING_STATUS = {
  PENDING: ['Pending', 'Waiting for a reply.'],
  QUOTED: ['Quote received', 'Review the price, then accept or decline.'],
  ACCEPTED: ['Accepted', 'This tradesperson is on the job.'],
  DECLINED: ['Declined', "They can't take this job."],
  CANCELLED: ['Cancelled', 'This request was cancelled.'],
  DISPUTED: ['Disputed', 'You raised a dispute.'],
}

export function distanceText(km) {
  if (typeof km !== 'number') return ''
  return km < 1 ? 'Less than 1 km away' : `About ${Math.round(km)} km away`
}

/* "R1 234,56" in South African style. A dash when there is no amount yet. */
export function formatCurrency(value) {
  if (value === null || value === undefined || value === '') return '\u2014'
  const amount = Number(value)
  if (!Number.isFinite(amount)) return '\u2014'
  return `R${amount.toLocaleString('en-ZA', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`
}

export function directionsUrl(street, area) {
  const destination = [street, area].filter(Boolean).join(', ')
  return `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(destination)}`
}
