import { useState } from 'react'
import { api } from './api'
import { Alert, Button, Field, Input } from './ui'

/* Edits the logged-in person's display name via PATCH /api/me. Only fullName
 * is writable: role, email and verification flags are untouched. The parent
 * receives the refreshed user payload so the header and cards update at once. */
export default function DisplayNameEditor({ me, onSaved }) {
  const [name, setName] = useState(me.fullName || '')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [ok, setOk] = useState('')

  async function save(e) {
    e.preventDefault()
    setError('')
    setOk('')
    if (saving) return
    const trimmed = name.trim()
    if (trimmed.length < 2 || trimmed.length > 60) {
      setError('Display name must be between 2 and 60 characters.')
      return
    }
    for (let i = 0; i < trimmed.length; i++) {
      if (trimmed.charCodeAt(i) < 0x20) {
        setError('Display name contains invalid characters.')
        return
      }
    }
    setSaving(true)
    try {
      const updated = await api('/me', {
        method: 'PATCH',
        body: { fullName: trimmed },
      })
      setName(updated.fullName)
      setOk('Display name saved.')
      onSaved?.(updated)
      window.dispatchEvent(new CustomEvent('fixr:me-updated'))
    } catch (err) {
      setError(err.status === 400 ? err.message : "We couldn't save your name. Try again.")
    } finally {
      setSaving(false)
    }
  }

  return (
    <form onSubmit={save} className="space-y-3">
      <Field label="Display name">
        <Input
          name="fullName"
          value={name}
          onChange={(e) => setName(e.target.value)}
          placeholder="e.g. Test Plumber"
          required
          maxLength={60}
        />
        <p className="mt-1 text-[11px] text-ink-muted">
          Between 2 and 60 characters. Your role and email stay the same.
        </p>
      </Field>
      {ok && <Alert tone="success">{ok}</Alert>}
      {error && <Alert>{error}</Alert>}
      <Button type="submit" className="w-full sm:w-auto" aria-busy={saving} disabled={saving}>
        {saving ? 'Saving...' : 'Save name'}
      </Button>
    </form>
  )
}
