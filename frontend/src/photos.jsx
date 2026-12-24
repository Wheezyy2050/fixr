import { useEffect, useRef, useState } from 'react'
import { ImageOff, Plus, Trash2 } from 'lucide-react'
import { api } from './api'
import { useAuthedImage } from './hooks'
import Sheet from './sheet'
import { Alert, Button } from './ui'

const MAX_BYTES = 5 * 1024 * 1024
const ALLOWED = ['image/jpeg', 'image/png', 'image/webp']

const KIND_LABEL = {
  ISSUE: 'Problem photo',
  COMPLETION: 'Completion photo',
}

const loadErrorMessage = (err) =>
  err.status === 403 ? "You can't view these photos." : "We couldn't load the photos. Try again."

/* Protected image: bytes are fetched with the JWT, then shown from a blob URL. */
export function AuthImage({ url, alt, className = '' }) {
  const { src, error } = useAuthedImage(url)

  if (error) {
    return (
      <span
        className={`grid place-items-center bg-canvas text-ink-muted ${className}`}
        aria-label={`${alt}. Could not load.`}
        role="img"
      >
        <ImageOff className="size-5" aria-hidden="true" />
      </span>
    )
  }
  if (!src) {
    return <span aria-hidden="true" className={`block animate-pulse bg-canvas ${className}`} />
  }
  return <img src={src} alt={alt} className={className} loading="lazy" />
}

/* Thumbnail grid with tap/click-to-enlarge and an optional delete per photo. */
export function PhotoGallery({ photos, onDelete = null, label = 'Job photos' }) {
  const [preview, setPreview] = useState(null)
  if (!photos?.length) return null

  return (
    <>
      <ul aria-label={label} className="grid grid-cols-3 gap-2 sm:grid-cols-4">
        {photos.map((photo) => {
          const kind = KIND_LABEL[photo.kind] ?? 'Photo'
          return (
            <li key={photo.id} className="relative min-w-0">
              <button
                type="button"
                onClick={() => setPreview(photo)}
                aria-label={`Enlarge ${kind.toLowerCase()}`}
                className="block w-full rounded-md"
              >
                <AuthImage
                  url={photo.url}
                  alt={kind}
                  className="aspect-square w-full rounded-md border border-line object-cover"
                />
              </button>
              {onDelete && photo.canDelete && (
                <button
                  type="button"
                  onClick={() => onDelete(photo)}
                  aria-label="Delete photo"
                  title="Delete photo"
                  className="absolute -right-1.5 -top-1.5 flex size-12 items-start justify-end"
                >
                  <span className="grid size-6 place-items-center rounded-full bg-ink text-white">
                    <Trash2 className="size-3.5" aria-hidden="true" />
                  </span>
                </button>
              )}
            </li>
          )
        })}
      </ul>

      <Sheet open={Boolean(preview)} onClose={() => setPreview(null)} title="Photo">
        {preview && (
          <div className="space-y-3">
            <AuthImage
              url={preview.url}
              alt={KIND_LABEL[preview.kind] ?? 'Job photo'}
              className="w-full rounded-md border border-line"
            />
            <p className="text-sm text-ink-muted">{KIND_LABEL[preview.kind] ?? 'Job photo'}</p>
          </div>
        )}
      </Sheet>
    </>
  )
}

/*
 * Loads the photos of one job and, when the viewer may upload a kind, offers a
 * picker. Used by the open-jobs board, the customer job cards and the provider
 * requests list.
 */
export function JobPhotoSection({
  jobId,
  kinds = ['ISSUE', 'COMPLETION'],
  canUpload = null,
  heading = null,
  onChanged = null,
}) {
  const [photos, setPhotos] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const inputRef = useRef(null)
  const requestId = useRef(0)

  async function reload() {
    const id = ++requestId.current
    try {
      const data = await api(`/jobs/${jobId}/photos`)
      if (id !== requestId.current) return
      setPhotos(data)
      setError('')
    } catch (err) {
      if (id !== requestId.current) return
      setError(loadErrorMessage(err))
    } finally {
      if (id === requestId.current) setLoading(false)
    }
  }

  useEffect(() => {
    let cancelled = false
    const id = ++requestId.current
    api(`/jobs/${jobId}/photos`)
      .then((data) => {
        if (cancelled || id !== requestId.current) return
        setPhotos(data)
        setError('')
      })
      .catch((err) => {
        if (cancelled || id !== requestId.current) return
        setError(loadErrorMessage(err))
      })
      .finally(() => {
        if (!cancelled && id === requestId.current) setLoading(false)
      })
    return () => {
      cancelled = true
      requestId.current += 1
    }
  }, [jobId])

  const max = canUpload === 'ISSUE' ? 3 : 2
  const uploadedOfKind = canUpload ? photos.filter((p) => p.kind === canUpload).length : 0
  const full = Boolean(canUpload) && uploadedOfKind >= max

  async function pick(e) {
    const file = e.target.files?.[0]
    e.target.value = ''
    if (!file || busy || !canUpload) return
    setError('')
    setNotice('')
    if (!ALLOWED.includes(file.type)) {
      setError('Use JPG, PNG, or WebP photos.')
      return
    }
    if (file.size > MAX_BYTES) {
      setError('Each photo must be 5 MB or smaller.')
      return
    }
    if (full) {
      setError(`You can add up to ${max} photos here.`)
      return
    }

    const data = new FormData()
    data.append('file', file)
    setBusy(true)
    try {
      await api(`/jobs/${jobId}/photos?kind=${canUpload}`, { method: 'POST', body: data })
      await reload()
      setNotice('Photo added.')
      onChanged?.()
    } catch (err) {
      setError(err.message || "We couldn't upload that photo. Try again.")
    } finally {
      setBusy(false)
    }
  }

  async function remove(photo) {
    if (busy) return
    setBusy(true)
    setError('')
    setNotice('')
    try {
      await api(`/jobs/${jobId}/photos/${photo.id}`, { method: 'DELETE' })
      setPhotos((list) => list.filter((p) => p.id !== photo.id))
      setNotice('Photo deleted.')
      onChanged?.()
    } catch (err) {
      setError(
        err.status === 403
          ? 'Only the person who uploaded this photo can delete it.'
          : "We couldn't delete that photo. Try again."
      )
    } finally {
      setBusy(false)
    }
  }

  if (loading) return null

  const groups = [
    { kind: 'ISSUE', title: 'Problem photos' },
    { kind: 'COMPLETION', title: 'Completion photos' },
  ]
    .filter((group) => kinds.includes(group.kind))
    .map((group) => ({
      ...group,
      items: photos.filter((photo) => photo.kind === group.kind),
    }))
    .filter((group) => group.items.length > 0 || canUpload === group.kind)

  if (groups.length === 0) {
    return error ? <Alert>{error}</Alert> : null
  }

  return (
    <div className="space-y-3">
      {heading && <p className="text-sm font-semibold">{heading}</p>}
      {groups.map((group) => (
        <div key={group.kind} className="space-y-2">
          <div className="flex items-baseline justify-between gap-3">
            <p className="text-sm font-semibold">{group.title}</p>
            <p className="text-sm text-ink-muted">
              {group.items.length}
              {canUpload === group.kind ? ` of ${max}` : ''}
            </p>
          </div>
          <PhotoGallery photos={group.items} onDelete={remove} label={group.title} />
          {canUpload === group.kind && (
            <div className="space-y-2">
              <input
                ref={inputRef}
                type="file"
                accept="image/jpeg,image/png,image/webp"
                className="hidden"
                onChange={pick}
              />
              <Button
                type="button"
                variant="secondary"
                className="w-full"
                disabled={busy || full}
                aria-busy={busy}
                onClick={() => inputRef.current?.click()}
              >
                <Plus className="size-5" aria-hidden="true" />
                {busy
                  ? 'Adding photo...'
                  : full
                    ? `All ${max} photos added`
                    : canUpload === 'ISSUE'
                      ? 'Add problem photo'
                      : 'Add after photo'}
              </Button>
            </div>
          )}
        </div>
      ))}
      {notice && (
        <p role="status" className="text-sm text-ink-muted">
          {notice}
        </p>
      )}
      {error && <Alert>{error}</Alert>}
    </div>
  )
}
