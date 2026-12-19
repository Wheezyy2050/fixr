import { useEffect, useRef, useState } from 'react'
import { FileText } from 'lucide-react'
import { api, openFile } from './api'
import { tradeLabel } from './constants'
import { Alert, Button, Card, Field, Textarea } from './ui'


export default function AdminDashboard() {
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [busyId, setBusyId] = useState(null)
  const [decliningId, setDecliningId] = useState(null)
  const [note, setNote] = useState('')
  const [noteError, setNoteError] = useState('')
  const noteRef = useRef(null)

  async function load() {
    try {
      setItems(await api('/admin/verifications'))
    } catch {
      setError("We couldn't load the requests. Refresh the page to try again.")
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
  }, [])

  async function decide(id, action, body) {
    if (busyId !== null) return
    setError('')
    setBusyId(id)
    try {
      await api(`/admin/verifications/${id}/${action}`, { method: 'POST', body })
      setDecliningId(null)
      setNote('')
      await load()
    } catch (err) {
      setError(
        err.status === 409
          ? 'Someone already reviewed this request.'
          : "We couldn't save that decision. Try again."
      )
    } finally {
      setBusyId(null)
    }
  }

  async function view(id, filename) {
    setError('')
    try {
      await openFile(`/admin/verifications/${id}/documents/${filename}`)
    } catch {
      setError("We couldn't open that document.")
    }
  }

  function startDecline(id) {
    setDecliningId(id)
    setNote('')
    setNoteError('')
  }

  function sendDecline(id) {
    if (note.trim() === '') {
      noteRef.current?.focus()
      setNoteError('Add a reason so the provider knows what to fix.')
      return
    }
    decide(id, 'decline', { note })
  }

  return (
    <main className="mx-auto max-w-lg space-y-4 px-4 pb-10 pt-6">
      <div className="space-y-1">
        <h2 className="text-2xl font-semibold tracking-tight">Verification requests</h2>
        <p className="text-sm text-ink-muted">
          Check each provider's documents. We delete the files when you decide.
        </p>
      </div>

      {error && <Alert>{error}</Alert>}
      {loading && <p className="text-sm text-ink-muted">Loading requests...</p>}

      {!loading && items.length === 0 && (
        <Card>
          <p className="text-center text-ink-muted">Nothing to review. New requests appear here.</p>
        </Card>
      )}

      <ul className="space-y-3">
        {items.map((r) => (
          <li key={r.id}>
            <Card>
              <h3 className="text-base font-semibold">{r.providerName}</h3>
              <p className="mt-1 text-sm text-ink-muted">
                {tradeLabel(r.trade)} ? {r.area}
              </p>
              <p className="text-sm text-ink-muted">
                Sent {new Date(r.submittedAt).toLocaleString('en-ZA', {
                  dateStyle: 'medium',
                  timeStyle: 'short',
                })}
              </p>

              <div className="mt-3 flex flex-wrap gap-2">
                {r.documents.map((name, i) => (
                  <Button
                    key={name}
                    type="button"
                    variant="secondary"
                    onClick={() => view(r.id, name)}
                  >
                    <FileText className="size-5" aria-hidden="true" />
                    Document {i + 1}
                  </Button>
                ))}
              </div>

              <div className="mt-4 grid grid-cols-2 gap-3">
                <Button
                  type="button"
                  aria-busy={busyId === r.id}
                  onClick={() => decide(r.id, 'approve')}
                >
                  {busyId === r.id && decliningId !== r.id ? 'Saving...' : 'Approve'}
                </Button>
                <Button type="button" variant="danger" onClick={() => startDecline(r.id)}>
                  Decline
                </Button>
              </div>

              {decliningId === r.id && (
                <div className="mt-4 space-y-3">
                  <Field label="Reason for the provider">
                    <Textarea
                      ref={noteRef}
                      value={note}
                      rows={3}
                      maxLength={500}
                      placeholder="e.g. The photo of your ID is blurry. Send a clearer one."
                      aria-invalid={noteError ? 'true' : undefined}
                      aria-describedby={noteError ? 'decline-error' : undefined}
                      onChange={(e) => {
                        setNote(e.target.value)
                        setNoteError('')
                      }}
                      onFocus={() => setNoteError('')}
                      onBlur={() => {
                        if (note.trim() === '') {
                          setNoteError('Add a reason so the provider knows what to fix.')
                        }
                      }}
                    />
                  </Field>
                  {noteError && (
                    <p id="decline-error" role="alert" className="text-sm text-red-700">
                      {noteError}
                    </p>
                  )}
                  <div className="grid grid-cols-2 gap-3">
                    <Button type="button" variant="secondary" onClick={() => setDecliningId(null)}>
                      Cancel
                    </Button>
                    <Button
                      type="button"
                      variant="danger"
                      aria-busy={busyId === r.id}
                      onClick={() => sendDecline(r.id)}
                    >
                      {busyId === r.id ? 'Saving...' : 'Send decision'}
                    </Button>
                  </div>
                </div>
              )}
            </Card>
          </li>
        ))}
      </ul>
    </main>
  )
}
