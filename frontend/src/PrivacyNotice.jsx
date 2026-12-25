import { ShieldAlert } from 'lucide-react'
import { Button } from './ui'

/**
 * Plain-language POPIA (Protection of Personal Information Act 4 of 2013) notice.
 * Honest about automated/shadow-mode verification and retention. Rendered as a
 * modal; the caller controls `open` and supplies `onClose`.
 */
export default function PrivacyNotice({ open, onClose }) {
  if (!open) return null

  return (
    <>
      <div
        aria-hidden="true"
        className="fixed inset-0 z-[60] bg-black/50 backdrop-blur-sm transition-opacity duration-200"
        onClick={onClose}
      />
      <div
        className="fixed left-[50%] top-[50%] z-[70] -translate-x-1/2 -translate-y-1/2 w-full max-w-md p-4 sm:p-6 rounded-xl border border-line bg-surface shadow-lg transition-all duration-200"
        role="dialog"
        aria-modal="true"
        aria-labelledby="popia-notice-title"
      >
        <div className="flex items-start gap-3 mb-4">
          <ShieldAlert className="size-6 shrink-0 text-accent mt-0.5" aria-hidden="true" />
          <div>
            <h2 id="popia-notice-title" className="text-base font-semibold text-ink">
              Your privacy & your documents
            </h2>
            <p className="mt-1 text-sm text-ink-muted">
              Protection of Personal Information Act 4 of 2013 (South Africa)
            </p>
          </div>
        </div>

        <p className="text-sm leading-7 text-ink mb-4">
          Before you upload ID or credential documents, Fixr asks for your
          explicit consent to process them for verification. Here&rsquo;s what
          that means, in plain language:
        </p>

        <ul className="space-y-3 text-sm leading-7 text-ink mb-4">
          <li>
            <span className="font-semibold">What we collect:</span> a copy of
            your ID/password document, trade registration or licence, and any
            expiry or registration number you submit.
          </li>
          <li>
            <span className="font-semibold">Why:</span> so Fixr can verify your
            trade credential and show you as a Verified Pro to customers.
          </li>
          <li>
            <span className="font-semibold">Automated checks:</span> uploaded
            documents may be run through an automated document pre-check
            (shadow-mode AI triage). It only advises Fixr staff &mdash; a real
            person always makes the final verification decision. No document
            content is ever shown publicly.
          </li>
          <li>
            <span className="font-semibold">How long we keep it:</span>
            documents are held only for the verification process and are purged
            under our retention policy once they&rsquo;re no longer needed.
          </li>
          <li>
            <span className="font-semibold">Your rights:</span> you can view
            your consent status and withdraw consent at any time. Withdrawing
            halts further automated processing of your documents.
          </li>
        </ul>

        <p className="text-sm text-ink-muted mb-4">
          You&rsquo;re not obliged to consent, but without it you can&rsquo;t
          submit verification documents. Read the{' '}
          <span className="font-medium underline underline-offset-4 hover:text-accent cursor-pointer">
            full Fixr Privacy Notice
          </span>{' '}
          for details on how we collect, use and protect your personal
          information.
        </p>

        <div className="flex justify-end gap-2 pt-3 border-t border-line">
          <Button
            type="button"
            variant="outline"
            onClick={onClose}
            className="w-auto"
          >
            I&rsquo;ll read it later
          </Button>
          <Button
            type="button"
            variant="accent"
            onClick={onClose}
            className="w-auto"
            aria-describedby="popia-notice-title"
          >
            Understood
          </Button>
        </div>
      </div>
    </>
  )
}
