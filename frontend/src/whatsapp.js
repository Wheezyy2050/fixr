/*
 * Builds a WhatsApp click-to-chat URL.
 *
 * `digits` must already be normalized international digits (no `+`, spaces,
 * dashes), e.g. `27821234567`. The message is URL-encoded.
 */
export function buildWhatsAppUrl(digits, message) {
  return `https://wa.me/${digits}?text=${encodeURIComponent(message)}`
}

import { formatCurrency } from './format'

/*
 * Price line for a customer-to-provider inquiry. Prefer the explicit agreed
 * price, while retaining visibility for legacy quote-only bookings.
 */
export function bookingPriceText(booking) {
  if (booking.agreedPrice != null) {
    const amount = formatCurrency(booking.agreedPrice)
    if (booking.agreedPriceStatus === 'APPROVED') return `Agreed price: ${amount} (Agreed)`
    if (booking.agreedPriceStatus === 'DECLINED') return `Quote: ${amount} (Declined)`
    return `Quote: ${amount} (Pending customer approval)`
  }
  const hasQuote =
    booking.callOutFee != null || booking.labor != null || booking.parts != null
  const price = hasQuote
    ? Number(booking.callOutFee ?? 0) + Number(booking.labor ?? 0) + Number(booking.parts ?? 0)
    : null
  return price == null
    ? 'Price: To be confirmed after checking details/photos'
    : `Agreed price: ${formatCurrency(price)}`
}

/*
 * Reads the Fixr support WhatsApp number from Vite env. Digits only.
 * Returns null when unset, so the caller can show a clean disabled message
 * instead of a broken link.
 */
export function supportWhatsappNumber() {
  const raw = import.meta.env.VITE_SUPPORT_WHATSAPP_NUMBER
  if (!raw) return null
  const digits = String(raw).replace(/\D/g, '')
  return digits || null
}
