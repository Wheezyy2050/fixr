import { useEffect, useRef, useState } from 'react'
import { Trash2, Upload } from 'lucide-react'
import { api, downloadFile } from './api'
import PrivacyNotice from './PrivacyNotice'
import { Alert, Button, Card, Field, Input, Select } from './ui'

const DOC_TYPES = [
  { value: 'GOV_ID', label: 'South African ID / passport (account-wide)' },
  { value: 'PROOF_OF_ADDRESS', label: 'Proof of address (account-wide)' },
  { value: 'PLUMBER_REGISTRATION', label: 'Plumber registration' },
  { value: 'ELECTRICAL_LICENCE', label: 'Electrical licence' },
  { value: 'TRADE_CERTIFICATE', label: 'Trade certificate' },
  { value: 'WORK_SAMPLE', label: 'Work sample' },
]

const TRADES = [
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

const MAX_BYTES = 10 * 1024 * 1024
const ALLOWED = ['image/jpeg', 'image/png', 'image/webp', 'application/pdf']

export default function Verification({ _me, _trades }) {
  const [consent, setConsent] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [showPrivacy, setShowPrivacy] = useState(false)
  const [documents, setDocuments] = useState([])
  const [busyId, setBusyId] = useState(null)
  const inputRef = useRef(null)
  const [form, setForm] = useState({
    docType: '',
    trade: '',
    registrationNumber: '',
    expiresAt: '',
  })

  const consentGiven = (type) =>
    consent?.purposes?.some(
      (p) => p.consentType === type && p.status === 'GRANTED',
    ) ?? false

  const uploadAllowed =
    consentGiven('VERIFICATION_DOCUMENTS') && consentGiven('CREDENTIAL_PROCESSING')

  const refresh = async () => {
    try {
      const [c] = await Promise.all([
        api('/popia/consent'),
        api('/providers/me/verification'),
      ])
      setConsent(c)
      const docs = c?.documents ?? []
      setDocuments(docs)
      setError('')
    } catch (err) {
      if (err.status === 404) {
        setConsent({ policyVersion: 'v1.0', purposes: [] })
        setDocuments([])
      } else {
        setError("We couldn't load your verification status. Try again.")
      }
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    Promise.all([api('/popia/consent'), api('/providers/me/verification')])
      .then(([c]) => {
        setConsent(c)
        const docs = c?.documents ?? []
        setDocuments(docs)
        setError('')
      })
      .catch((err) => {
        if (err.status === 404) {
          setConsent({ policyVersion: 'v1.0', purposes: [] })
          setDocuments([])
        } else {
          setError("We couldn't load your verification status. Try again.")
        }
      })
      .finally(() => setLoading(false))
  }, [])

  async function grant(consentType, purpose) {
    setError('')
    try {
      await api('/popia/consent', {
        method: 'POST',
        body: { consentType, purpose },
      })
      await refresh()
      setNotice('Consent recorded. You can now upload verification documents.')
    } catch (err) {
      setError(err.message || "We couldn't record your consent. Try again.")
    }
  }

  async function withdraw(consentType) {
    if (!window.confirm('Withdrawing consent halts further automated processing of your documents. Continue?')) return
    setError('')
    try {
      await api(`/popia/consent/${consentType}`, { method: 'DELETE' })
      await refresh()
      setNotice('Consent withdrawn. Automated processing of your documents has stopped.')
    } catch (err) {
      setError(err.message || "We couldn't withdraw consent. Try again.")
    }
  }

  async function pick(e) {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file || busyId) return
    setError('')
    setNotice('')
    if (!ALLOWED.includes(file.type)) {
      setError('Use JPG, PNG, WebP, or PDF documents.')
      return
    }
    if (file.size > MAX_BYTES) {
      setError('Each document must be 10 MB or smaller.')
      return
    }
    if (!uploadAllowed) {
      setError('Please give both consents above before uploading documents.')
      return
    }

    const formData = new FormData()
    formData.append('file', file)
    if (form.docType) formData.append('docType', form.docType)
    if (form.trade) formData.append('trade', form.trade)
    if (form.registrationNumber) formData.append('registrationNumber', form.registrationNumber)
    if (form.expiresAt) formData.append('expiresAt', form.expiresAt)

    setBusyId('upload')
    try {
      await api('/providers/me/verification/documents', {
        method: 'POST',
        body: formData,
      })
      setNotice('Document uploaded. It will be reviewed by Fixr staff.')
      await refresh()
    } catch (err) {
      setError(err.message || "We couldn't upload that document. Try again.")
    } finally {
      setBusyId(null)
    }
  }

  async function removeDocument(id) {
    if (busyId) return
    if (!window.confirm('Remove this document?')) return
    setBusyId(id)
    try {
      await api(`/verification/documents/${id}`, { method: 'DELETE' })
      setDocuments((list) => list.filter((d) => d.id !== id))
      setNotice('Document removed.')
    } catch (err) {
      setError(err.status === 403 ? "Only you can remove this document." : "We couldn't remove that document.")
    } finally {
      setBusyId(null)
    }
  }

  function openDoc(contentUrl, filename) {
    /* downloadFile prepends /api; contentUrl already carries it. */
    const path = contentUrl.startsWith('/api') ? contentUrl.slice(4) : contentUrl
    downloadFile(path, filename).catch(() => {
      setError("We couldn't open that document. Try again.")
    })
  }

  return (
    <section className="space-y-4">
      {showPrivacy && <PrivacyNotice open={true} onClose={() => setShowPrivacy(false)} />}

      {/* Consent */}
      <Card className="space-y-3">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0 space-y-1">
            <h2 className="text-base font-semibold">Verification consent</h2>
            <p className="text-sm text-ink-muted">
              Fixr needs your explicit consent (POPIA Act 4 of 2013) before you
              can upload ID or trade credential documents for verification.
            </p>
          </div>
          {consent && (
            <span className={`inline-flex items-center gap-1.5 rounded-md px-2.5 py-1 text-xs font-medium ${
              uploadAllowed ? 'bg-signal-soft text-signal border border-signal/20' : 'bg-surface-soft text-ink-muted border border-line'
            }`}>
              {uploadAllowed ? 'Consent active' : 'Consent required'}
            </span>
          )}
        </div>

        <fieldset className="space-y-2 border-t border-line pt-3">
          <legend className="mb-1 text-sm font-medium text-ink">I consent to Fixr processing:</legend>
          <label
            className={`flex min-h-12 cursor-pointer items-start gap-3 rounded-md border p-3 transition-colors duration-200 ${
              consentGiven('VERIFICATION_DOCUMENTS')
                ? 'border-accent bg-accent-soft'
                : 'border-control bg-surface hover:border-ink/40 hover:bg-surface-soft'
            }`}
          >
            <input
              type="checkbox"
              checked={consentGiven('VERIFICATION_DOCUMENTS')}
              onChange={() =>
                consentGiven('VERIFICATION_DOCUMENTS')
                  ? withdraw('VERIFICATION_DOCUMENTS')
                  : grant('VERIFICATION_DOCUMENTS', 'Verification document uploads')
              }
              className="mt-1 size-5 shrink-0 accent-accent"
            />
            <div className="flex-1 leading-6">
              <p className="text-sm text-ink font-medium">
                My verification documents (ID, proof of address, trade certificates)
              </p>
              <p className="text-xs text-ink-muted">
                So Fixr can verify your trade credential for the Verified Pro badge.
              </p>
            </div>
          </label>
          <label
            className={`flex min-h-12 cursor-pointer items-start gap-3 rounded-md border p-3 transition-colors duration-200 ${
              consentGiven('CREDENTIAL_PROCESSING')
                ? 'border-accent bg-accent-soft'
                : 'border-control bg-surface hover:border-ink/40 hover:bg-surface-soft'
            }`}
          >
            <input
              type="checkbox"
              checked={consentGiven('CREDENTIAL_PROCESSING')}
              onChange={() =>
                consentGiven('CREDENTIAL_PROCESSING')
                  ? withdraw('CREDENTIAL_PROCESSING')
                  : grant(
                      'CREDENTIAL_PROCESSING',
                      'Credential processing and automated pre-checks',
                    )
              }
              className="mt-1 size-5 shrink-0 accent-accent"
            />
            <div className="flex-1 leading-6">
              <p className="text-sm text-ink font-medium">
                My credentials, including automated pre-checks
              </p>
              <p className="text-xs text-ink-muted">
                Uploaded documents may be run through an automated document
                pre-check (shadow-mode AI triage). It only advises Fixr staff
                &mdash; a real person always makes the final verification
                decision.
              </p>
            </div>
          </label>
        </fieldset>

        <p className="text-sm text-ink-muted">
          You&rsquo;re not obliged to consent, but without it you can&rsquo;t
          submit verification documents.{' '}
          <button
            type="button"
            onClick={() => setShowPrivacy(true)}
            className="font-medium underline underline-offset-4 hover:text-accent text-accent"
          >
            Read our privacy notice
          </button>{' '}
          for how we collect, use and protect your personal information.
        </p>

        {loading ? (
          <p className="text-xs text-ink-muted">Updating consent&hellip;</p>
        ) : null}
        {error && <Alert>{error}</Alert>}
        {notice && <Alert tone="success">{notice}</Alert>}
      </Card>

      {/* Upload */}
      <Card className="space-y-3">
        <div className="flex items-baseline justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold">Upload a document</h2>
            <p className="text-sm text-ink-muted">
              JPG, PNG, WebP or PDF &middot; up to 10 MB &middot; 1 document at a time.
            </p>
          </div>
          {busyId === 'upload' && (
            <span className="text-xs text-ink-muted">Uploading&hellip;</span>
          )}
        </div>

        <Field label="Document type">
          <Select
            name="docType"
            value={form.docType}
            onChange={(e) => setForm({ ...form, docType: e.target.value })}
            disabled={!uploadAllowed}
          >
            <option value="">Choose a document type</option>
            {DOC_TYPES.map((t) => (
              <option key={t.value} value={t.value} disabled={!uploadAllowed}>
                {t.label}
              </option>
            ))}
          </Select>
          <p className="text-xs text-ink-muted">
            ID and proof of address are account-wide; trade documents apply to one trade.
          </p>
        </Field>

        {tradeSelector(!uploadAllowed, form, setForm)}

        <Field label="Registration number (optional)">
          <Input
            name="registrationNumber"
            value={form.registrationNumber}
            onChange={(e) => setForm({ ...form, registrationNumber: e.target.value })}
            placeholder="e.g. PIRB 12345"
            maxLength="100"
            disabled={!uploadAllowed}
          />
        </Field>
        <Field label="Expiry date (optional)">
          <Input
            name="expiresAt"
            value={form.expiresAt}
            onChange={(e) => setForm({ ...form, expiresAt: e.target.value })}
            type="date"
            disabled={!uploadAllowed}
          />
        </Field>

        <div className="space-y-2">
          <input
            ref={inputRef}
            type="file"
            accept=".jpg,.png,.webp,.pdf"
            className="hidden"
            onChange={pick}
          />
          <Button
            type="button"
            variant={uploadAllowed ? 'accent' : 'secondary'}
            className="w-full"
            disabled={busyId === 'upload' || !uploadAllowed}
            aria-busy={busyId === 'upload'}
            onClick={() => inputRef.current?.click()}
          >
            <Upload className="size-5" aria-hidden="true" />
            {busyId === 'upload'
              ? 'Uploading&hellip;'
              : !uploadAllowed
                ? 'Give both consents first'
                : 'Choose document'}
          </Button>
        </div>
        {!uploadAllowed && (
          <p className="text-sm text-ink-muted">
            Uploads are blocked until you record both consents above.
          </p>
        )}
        {error && !notice && <Alert>{error}</Alert>}
      </Card>

      {/* Your documents */}
      {documents.length > 0 && (
        <Card className="space-y-3">
          <h2 className="text-base font-semibold">Your documents</h2>
          <ul className="divide-y divide-line">
            {documents.map((doc) => (
              <li key={doc.id} className="py-3 flex flex-wrap items-start justify-between gap-3 sm:items-center sm:justify-between">
                <div className="min-w-0 flex-1 space-y-0.5">
                  <p className="text-sm text-ink">{doc.originalFilename}</p>
                  <p className="text-xs text-ink-muted">
                    {tradeLabel(doc.trade)} &middot; {doc.docType}&nbsp;·&nbsp;{formatSize(doc.sizeBytes)}&nbsp;·&nbsp;{statusText(doc.status)}
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  {doc.contentUrl && (
                    <Button
                      type="button"
                      variant="outline"
                      className="min-w-[44px]"
                      onClick={() => openDoc(doc.contentUrl, doc.originalFilename)}
                      disabled={busyId === doc.id}
                    >
                      Open
                    </Button>
                  )}
                  <Button
                    type="button"
                    variant="outline"
                    className="min-w-[44px]"
                    onClick={() => removeDocument(doc.id)}
                    disabled={busyId === doc.id}
                    aria-label={`Remove ${doc.originalFilename}`}
                  >
                    <Trash2 className="size-4" aria-hidden="true" />
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        </Card>
      )}

      {!loading && documents.length === 0 && !error && !notice && (
        <p className="text-sm text-ink-muted">
          No documents uploaded yet. Give your consent above, then upload your
          first ID or credential document.
        </p>
      )}
    </section>
  )
}

function tradeSelector(disabled, form, setForm) {
  return (
    <Field label="Trade (for trade documents)">
      <Select
        name="trade"
        value={form.trade}
        onChange={(e) => setForm({ ...form, trade: e.target.value })}
        disabled={disabled}
      >
        <option value="" disabled>
          Leave blank for ID / proof of address
        </option>
        {TRADES.map((t) => (
          <option key={t.value} value={t.value} disabled={disabled}>
            {t.label}
          </option>
        ))}
      </Select>
    </Field>
  )
}

function tradeLabel(trade) {
  if (!trade) return 'Account-wide'
  const found = TRADES.find((t) => t.value === trade)
  return found ? found.label : trade
}

function formatSize(bytes) {
  if (!bytes) return '0 B'
  const k = 1024
  const sizes = ['B', 'KB', 'MB', 'GB']
  const i = Math.floor(Math.log(bytes) / Math.log(k))
  return `${parseFloat((bytes / Math.pow(k, i)).toFixed(2))} ${sizes[i]}`
}

function statusText(status) {
  const map = { ACTIVE: 'Active', PURGED: 'Purged' }
  return map[status] ?? status
}
