import { BadgeCheck } from 'lucide-react'

export const VERIFIED_PRO_NOTE =
  'Earned through customer ratings (5+ rated jobs, 4.5★+). Not an ID or background check.'

export default function VerifiedProBadge({ provider, compact = false }) {
  if (!provider?.ratingVerified) return null
  const note = provider.verificationMinReviews && provider.verificationMinRating
    ? `Earned through customer ratings (${provider.verificationMinReviews}+ rated jobs, ${Number(provider.verificationMinRating).toFixed(1)}★+). Not an ID or background check.`
    : VERIFIED_PRO_NOTE
  return (
    <span
      title={note}
      tabIndex={0}
      aria-label={`Verified Pro. ${note}`}
      className={`inline-flex max-w-full items-center gap-1 rounded-sm border border-accent/30 bg-accent-soft px-2 py-1 text-xs font-semibold text-accent ${compact ? '' : 'whitespace-nowrap'}`}
    >
      <BadgeCheck className="size-4 shrink-0" aria-hidden="true" />
      <span>Verified Pro</span>
    </span>
  )
}
