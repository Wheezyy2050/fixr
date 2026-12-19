import { useEffect, useState } from 'react'
import { FileText, X } from 'lucide-react'
import { api } from './api'
import { Alert, Button, Card, IconButton, VerifiedMark } from './ui'

const MAX_FILES = 3
const MAX_MB = 5
const ALLOWED = ['image/jpeg', 'image/png', 'image/webp', 'application/pdf']

export default function VerificationCard({ hasProfile, verified }) {
  const [request, setRequest] = useState(null)
  const [loading, setLoading] = useState(true)
  const [files, setFiles] = useState([])
  const [sending, setSending] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    api('/verification/mine')
      .then(setRequest)
      .catch((err) => {
        if (err.status !== 404) setError("We couldn't load your verification status.")
      })
      .finally(() => setLoading(false))
  }, [])

  function onPick(e) {
    const picked = Array.from(e.target.files)
    e.target.value = ''
    if (files.length + picked.length > MAX_FILES) {
      setError(`You can send up to ${MAX_FILES} documents.`)
      return
    }
    if (picked.some((f) => !ALLOWED.includes(f.type))) {
      setError('Use JPG, PNG, WebP, or PDF files.')
      return
    }
    if (picked.some((f) => f.size > MAX_MB * 1024 * 1024)) {
      setError(`Each document must be ${MAX_MB} MB or smaller.`)
      return
    }
    setError('')
    setFiles([...files, ...picked])
  }

  const removeFile = (index) => setFiles(files.filter((_, i) => i !== index))

  async function submit(e) {
    e.preventDefault()
    if (sending) return
    if (files.length === 0) {
      setError('Add at least one document.')
      return
    }
    setError('')
    setSending(true)
    try {
      const data = new FormData()
      files.forEach((f) => data.append('files', f))
      setRequest(await api('/verification', { method: 'POST', body: data }))
      setFiles([])
    } catch (err) {
      setError(
        err.status === 409
          ? 'You already have a request under review.'
          : err.status === 400
            ? 'Send 1 to 3 documents. Use JPG, PNG, WebP, or PDF files up to 5 MB.'
            : "We couldn't send your documents. Try again."
      )
    } finally {
      setSending(false)
    }
  }

  if (!hasProfile || loading) return null

  const status = request?.status

  return (
    <section className="space-y-3">
      <h3 className="text-lg font-semibold tracking-tight">Get verified</h3>
      <Card className="space-y-4">
        {verified ? (
          <>
            <VerifiedMark />
            <p className="text-sm leading-6">
              Fixr checked your documents. Customers see a Verified mark on your profile.
            </p>
          </>
        ) : status === 'PENDING' ? (
          <Alert tone="info">
            Our team is reviewing your documents. Your Verified mark appears once they're approved.
          </Alert>
        ) : (
          <form onSubmit={submit} className="space-y-4" noValidate>
            {status === 'DECLINED' && (
              <Alert>
                {`We couldn't verify you yet. ${request.reviewerNote} Send new documents to try again.`}
              </Alert>
            )}

            <p className="text-sm leading-6">
              Customers trust verified tradespeople. Send a photo of your ID or passport and proof
              of your trade, such as a trade certificate or registration.
            </p>
            <p className="text-sm leading-6 text-ink-muted">
              Only the Fixr review team can open these files, and we delete them after the review.
            </p>

            <label className="flex min-h-12 cursor-pointer items-center justify-center gap-2 rounded-ui border border-dashed border-line-strong bg-surface px-4 py-3 text-base font-medium text-ink transition-colors duration-150 hover:bg-canvas has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-accent">
              <FileText className="size-5" aria-hidden="true" />
              Choose documents ({files.length} of {MAX_FILES})
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp,application/pdf"
                multiple
                className="sr-only"
                onChange={onPick}
              />
            </label>

            {files.length > 0 && (
              <ul className="space-y-2">
                {files.map((f, i) => (
                  <li key={`${f.name}-${i}`} className="flex items-center gap-3">
                    <FileText className="size-5 shrink-0 text-ink-muted" aria-hidden="true" />
                    <span className="min-w-0 flex-1 truncate text-sm">{f.name}</span>
                    <IconButton label="Remove document" onClick={() => removeFile(i)}>
                      <X className="size-5" aria-hidden="true" />
                    </IconButton>
                  </li>
                ))}
              </ul>
            )}

            {error && <Alert>{error}</Alert>}

            <Button type="submit" className="w-full" aria-busy={sending}>
              {sending ? 'Sending...' : 'Submit for review'}
            </Button>
          </form>
        )}
      </Card>
    </section>
  )
}
