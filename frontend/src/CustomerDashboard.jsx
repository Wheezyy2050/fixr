import { useEffect, useMemo, useState } from 'react'
import { ClipboardList, ImagePlus, Plus, X } from 'lucide-react'
import { api } from './api'
import { TRADES, tradeLabel } from './constants'
import {
  Alert, BottomNav, Button, Card, Field, IconButton, Input, Select, StatusLabel, Textarea,
} from './ui'

const EMPTY = { trade: 'PLUMBER', title: '', description: '', area: '' }
const MAX_PHOTOS = 4
const MAX_MB = 5
const ALLOWED = ['image/jpeg', 'image/png', 'image/webp']

const NAV = [
  { id: 'jobs', label: 'My jobs', Icon: ClipboardList },
  { id: 'post', label: 'Post a job', Icon: Plus },
]

export default function CustomerDashboard() {
  const [tab, setTab] = useState('jobs')
  const [jobs, setJobs] = useState([])
  const [form, setForm] = useState(EMPTY)
  const [files, setFiles] = useState([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  const previews = useMemo(() => files.map((f) => URL.createObjectURL(f)), [files])
  useEffect(() => () => previews.forEach((u) => URL.revokeObjectURL(u)), [previews])

  async function loadJobs() {
    try {
      setJobs(await api('/jobs/mine'))
    } catch {
      setError("We couldn't load your jobs. Refresh the page to try again.")
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadJobs()
  }, [])

  const update = (e) => setForm({ ...form, [e.target.name]: e.target.value })

  function onPick(e) {
    const picked = Array.from(e.target.files)
    e.target.value = ''
    if (files.length + picked.length > MAX_PHOTOS) {
      setError(`You can add up to ${MAX_PHOTOS} photos.`)
      return
    }
    if (picked.some((f) => !ALLOWED.includes(f.type))) {
      setError('Use JPG, PNG, or WebP photos.')
      return
    }
    if (picked.some((f) => f.size > MAX_MB * 1024 * 1024)) {
      setError(`Each photo must be ${MAX_MB} MB or smaller.`)
      return
    }
    setError('')
    setFiles([...files, ...picked])
  }

  const removeFile = (index) => setFiles(files.filter((_, i) => i !== index))

  async function submit(e) {
    e.preventDefault()
    setError('')
    setSaving(true)
    try {
      const job = await api('/jobs', { method: 'POST', body: form })

      let photoProblem = false
      if (files.length > 0) {
        const data = new FormData()
        files.forEach((f) => data.append('files', f))
        try {
          await api(`/jobs/${job.id}/photos`, { method: 'POST', body: data })
        } catch {
          photoProblem = true
        }
      }

      setForm(EMPTY)
      setFiles([])
      await loadJobs()
      setTab('jobs')
      if (photoProblem) {
        setError("Your job is posted, but the photos didn't upload.")
      }
    } catch (err) {
      setError(
        err.status === 400
          ? 'Fill in every field, then try again.'
          : "We couldn't post your job. Try again."
      )
    } finally {
      setSaving(false)
    }
  }

  return (
    <>
      <main className="mx-auto max-w-lg space-y-4 px-4 pb-28 pt-6">
        {error && <Alert>{error}</Alert>}

        {tab === 'post' && (
          <section className="space-y-4">
            <h2 className="text-2xl font-semibold tracking-tight">Post a job</h2>
            <Card>
              <form onSubmit={submit} className="space-y-4">
                <Field label="Trade needed">
                  <Select name="trade" value={form.trade} onChange={update}>
                    {TRADES.map((t) => (
                      <option key={t.value} value={t.value}>{t.label}</option>
                    ))}
                  </Select>
                </Field>
                <Field label="Job title">
                  <Input
                    name="title"
                    value={form.title}
                    onChange={update}
                    maxLength={120}
                    placeholder="e.g. Leaking geyser"
                    required
                  />
                </Field>
                <Field label="What's wrong?">
                  <Textarea
                    name="description"
                    value={form.description}
                    onChange={update}
                    maxLength={2000}
                    rows={4}
                    required
                  />
                </Field>
                <Field label="Area">
                  <Input
                    name="area"
                    value={form.area}
                    onChange={update}
                    placeholder="e.g. Midrand, Gauteng"
                    required
                  />
                </Field>

                <div className="space-y-3">
                  <span className="block text-sm font-medium text-ink">Photos (optional)</span>
                  <label className="flex min-h-12 cursor-pointer items-center justify-center gap-2 rounded-ui border border-dashed border-line-strong bg-surface px-4 py-3 text-base font-medium text-ink transition-colors duration-150 hover:bg-canvas has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-accent">
                    <ImagePlus className="size-5" aria-hidden="true" />
                    Add photos ({files.length} of {MAX_PHOTOS})
                    <input
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      multiple
                      className="sr-only"
                      onChange={onPick}
                      disabled={files.length >= MAX_PHOTOS}
                    />
                  </label>

                  {files.length > 0 && (
                    <ul className="space-y-2">
                      {previews.map((url, i) => (
                        <li key={url} className="flex items-center gap-3">
                          <img
                            src={url}
                            alt=""
                            className="size-14 rounded-small border border-line object-cover"
                          />
                          <span className="min-w-0 flex-1 truncate text-sm">{files[i].name}</span>
                          <IconButton label="Remove photo" onClick={() => removeFile(i)}>
                            <X className="size-5" aria-hidden="true" />
                          </IconButton>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>

                <Button type="submit" disabled={saving} className="w-full">
                  {saving ? 'Posting...' : 'Post job'}
                </Button>
              </form>
            </Card>
          </section>
        )}

        {tab === 'jobs' && (
          <section className="space-y-4">
            <h2 className="text-2xl font-semibold tracking-tight">My jobs</h2>
            {loading && <p className="text-sm text-ink-muted">Loading your jobs...</p>}

            {!loading && jobs.length === 0 && (
              <Card className="space-y-4 text-center">
                <p className="text-ink-muted">
                  You haven't posted a job yet. Post one to start booking a tradesperson.
                </p>
                <Button onClick={() => setTab('post')}>Post a job</Button>
              </Card>
            )}

            <ul className="space-y-3">
              {jobs.map((job) => (
                <li key={job.id}>
                  <Card>
                    <div className="flex items-start justify-between gap-3">
                      <h3 className="text-base font-semibold">{job.title}</h3>
                      <StatusLabel status={job.status} />
                    </div>
                    <p className="mt-1 text-sm text-ink-muted">
                      {tradeLabel(job.trade)} · {job.area} ·{' '}
                      {new Date(job.createdAt).toLocaleDateString('en-ZA')}
                    </p>
                    <p className="mt-3 text-sm leading-6">{job.description}</p>
                    {job.photoUrls?.length > 0 && (
                      <div className="mt-3 grid grid-cols-4 gap-2">
                        {job.photoUrls.map((url) => (
                          <a key={url} href={url} target="_blank" rel="noreferrer">
                            <img
                              src={url}
                              alt="Photo of the problem"
                              loading="lazy"
                              className="aspect-square w-full rounded-small border border-line object-cover"
                            />
                          </a>
                        ))}
                      </div>
                    )}
                  </Card>
                </li>
              ))}
            </ul>
          </section>
        )}
      </main>

      <BottomNav items={NAV} active={tab} onChange={setTab} />
    </>
  )
}