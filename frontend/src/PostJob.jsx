import { useEffect, useMemo, useRef, useState } from 'react'
import { Check, Plus, X } from 'lucide-react'
import { api } from './api'
import { TRADES } from './constants'
import LocationControl from './LocationControl'
import { Alert, Button, Card, Field, Input, PageHeader, Select, Textarea } from './ui'

const MAX_PHOTOS = 3
const MAX_MB = 5
const ALLOWED = ['image/jpeg', 'image/png', 'image/webp']
const TITLE_EXAMPLE = 'Geyser dripping from valve'

const STEPS = [
  { id: 'details', label: 'Details' },
  { id: 'schedule', label: 'Schedule' },
  { id: 'confirm', label: 'Confirm' },
]

/* Slim, tappable progress bar. Completed steps step back; future steps wait. */
function Stepper({ step, onStep }) {
  return (
    <ol
      aria-label="Post a job steps"
      className="flex items-stretch gap-1 rounded-md border border-line bg-surface p-1"
    >
      {STEPS.map((item, index) => {
        const complete = index < step
        const current = index === step
        return (
          <li key={item.id} className="min-w-0 flex-1">
            <button
              type="button"
              disabled={!complete}
              aria-current={current ? 'step' : undefined}
              onClick={() => complete && onStep(index)}
              className={`flex min-h-12 w-full min-w-0 items-center justify-center gap-1.5 rounded-sm px-1 text-sm font-medium transition-colors duration-200 ${
                current
                  ? 'bg-ink text-white'
                  : complete
                    ? 'text-ink hover:bg-surface-soft'
                    : 'text-ink-muted'
              } disabled:cursor-default`}
            >
              <span
                aria-hidden="true"
                className={`grid size-5 shrink-0 place-items-center rounded-full border text-[10px] tabular-nums ${
                  current
                    ? 'border-white/40 bg-white/10 text-white'
                    : complete
                      ? 'border-accent bg-accent text-white'
                      : 'border-control text-ink-muted'
                }`}
              >
                {complete ? <Check className="size-3" /> : index + 1}
              </span>
              <span className="truncate">{item.label}</span>
            </button>
          </li>
        )
      })}
    </ol>
  )
}

function SummaryRow({ label, children, onChange }) {
  return (
    <div className="flex items-baseline justify-between gap-3 py-1.5">
      <dt className="shrink-0 text-ink-muted">{label}</dt>
      <dd className="flex min-w-0 items-baseline gap-2 text-right">
        <span className="min-w-0 break-words">{children}</span>
        {onChange && (
          <button
            type="button"
            onClick={onChange}
            className="inline-flex min-h-12 shrink-0 items-center text-sm font-medium text-accent hover:underline"
          >
            Change
          </button>
        )}
      </dd>
    </div>
  )
}

export default function PostJob({ form, setForm, files, setFiles, onPosted }) {
  const [step, setStep] = useState(0)
  const [stepError, setStepError] = useState('')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [uploadError, setUploadError] = useState('')
  const [createdJobId, setCreatedJobId] = useState(null)
  const [locationNotice, setLocationNotice] = useState('')
  const inputRef = useRef(null)

  const previews = useMemo(() => files.map((f) => URL.createObjectURL(f)), [files])
  useEffect(() => () => previews.forEach((u) => URL.revokeObjectURL(u)), [previews])

  const coords =
    Number.isFinite(form.latitude) && Number.isFinite(form.longitude)
      ? { latitude: form.latitude, longitude: form.longitude }
      : null

  /*
   * The typed area and the browser point are independent inputs. If the area
   * changes while a point is attached, drop the point instead of pairing two
   * different places silently.
   */
  function update(e) {
    const { name, value } = e.target
    const hadLocation = coords !== null
    setStepError('')
    setForm({
      ...form,
      [name]: value,
      ...(name === 'area' && hadLocation ? { latitude: null, longitude: null } : {}),
    })
    if (name === 'area' && hadLocation) {
      setLocationNotice(
        'Area changed, so the browser location was removed. Add it again only if it matches the new area.'
      )
    }
  }

  function changeLocation(c) {
    setLocationNotice('')
    setForm({
      ...form,
      latitude: c ? c.latitude : null,
      longitude: c ? c.longitude : null,
    })
  }

  function onPick(e) {
    const picked = Array.from(e.target.files)
    e.target.value = ''
    if (createdJobId) return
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

  /* Each step only advances when its own fields are complete. */
  function goNext() {
    if (step === 0) {
      if (!form.trade || !form.title.trim() || !form.description.trim()) {
        setStepError('Choose a trade, add a title and describe the problem.')
        return
      }
    }
    if (step === 1 && !form.area.trim()) {
      setStepError('Add the suburb or area where the job is.')
      return
    }
    setStepError('')
    setStep((current) => Math.min(current + 1, STEPS.length - 1))
  }

  function goToStep(next) {
    setStepError('')
    setStep(next)
  }

  /*
   * Uploads the given files one by one to the job that already exists and keeps
   * only the files that failed, so a retry never duplicates the job.
   */
  async function uploadPhotos(jobId, list) {
    let remaining = [...list]
    for (const file of list) {
      const data = new FormData()
      data.append('file', file)
      try {
        await api(`/jobs/${jobId}/photos?kind=ISSUE`, { method: 'POST', body: data })
        remaining = remaining.filter((f) => f !== file)
        setFiles([...remaining])
      } catch (err) {
        setUploadError(err.message || "We couldn't upload your photos.")
        return false
      }
    }
    return true
  }

  async function submit(e) {
    e.preventDefault()
    if (saving) return
    setError('')
    setSaving(true)
    try {
      /* The job already exists: only retry the failed photo uploads. */
      if (createdJobId) {
        setUploadError('')
        const uploaded = await uploadPhotos(createdJobId, files)
        if (uploaded) {
          setCreatedJobId(null)
          onPosted(false)
        }
        return
      }

      const job = await api('/jobs', {
        method: 'POST',
        body: { ...form, streetAddress: form.streetAddress.trim() || null },
      })

      if (files.length === 0) {
        onPosted(false)
        return
      }

      setUploadError('')
      setCreatedJobId(job.id)
      const uploaded = await uploadPhotos(job.id, files)
      if (uploaded) {
        setCreatedJobId(null)
        onPosted(false)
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

  function handleSubmit(e) {
    e.preventDefault()
    if (step < STEPS.length - 1) {
      goNext()
      return
    }
    submit(e)
  }

  function skipPhotos() {
    setCreatedJobId(null)
    setUploadError('')
    onPosted(true)
  }

  const photoCount = files.length

  return (
    <section className="space-y-4">
      <PageHeader
        eyebrow="New request"
        title="Post a job"
        description="Share the problem, your area and a photo or two. Providers come to you with quotes."
      />
      <Card>
        <div className="space-y-4">
          <Stepper step={step} onStep={goToStep} />

          <form onSubmit={handleSubmit} className="space-y-4" noValidate>
            {step === 0 && (
              <div className="space-y-4" role="group" aria-label="Job details">
                <Field label="Trade needed">
                  <Select name="trade" value={form.trade} onChange={update} required>
                    <option value="" disabled>Choose a trade...</option>
                    {TRADES.map((t) => (
                      <option key={t.value} value={t.value}>{t.label}</option>
                    ))}
                  </Select>
                </Field>

                <div className="space-y-2">
                  <Field label="Job title">
                    <Input
                      name="title"
                      value={form.title}
                      onChange={update}
                      maxLength={120}
                      placeholder="What needs fixing?"
                      required
                    />
                  </Field>
                  {form.title === '' && (
                    <button
                      type="button"
                      onClick={() => setForm({ ...form, title: TITLE_EXAMPLE })}
                      className="inline-flex min-h-12 items-center rounded-md border border-control bg-canvas px-4 text-sm text-ink transition-colors duration-150 hover:bg-surface"
                    >
                      {TITLE_EXAMPLE}
                    </button>
                  )}
                </div>

                <Field label="What's wrong?">
                  <Textarea
                    name="description"
                    value={form.description}
                    onChange={update}
                    maxLength={2000}
                    rows={5}
                    placeholder="Describe what started and if water/power is off"
                    required
                  />
                </Field>
              </div>
            )}

            {step === 1 && (
              <div className="space-y-4" role="group" aria-label="Where and when">
                <Field label="Suburb or area">
                  <Input
                    name="area"
                    value={form.area}
                    onChange={update}
                    placeholder="e.g. Midrand, Gauteng"
                    autoComplete="address-level2"
                    required
                  />
                </Field>

                <div className="space-y-1.5">
                  <Field label="Street address (optional)">
                    <Input
                      name="streetAddress"
                      value={form.streetAddress}
                      onChange={update}
                      maxLength={200}
                      placeholder="e.g. 12 Example Road"
                      autoComplete="street-address"
                      aria-describedby="street-hint"
                    />
                  </Field>
                  <p id="street-hint" className="text-sm text-ink-muted">
                    Providers see your suburb. Your street address stays hidden until a
                    tradesperson accepts your job.
                  </p>
                </div>

                <LocationControl
                  purpose="Optional. Press the button to add your current location, saved about 1 km wide, so providers can see roughly how far away the job is. It is only added when you ask."
                  coords={coords}
                  onChange={changeLocation}
                />

                {locationNotice ? (
                  <Alert tone="info">{locationNotice}</Alert>
                ) : (
                  <p className="text-sm text-ink-muted" role="status">
                    {coords
                      ? 'Location added. Make sure it matches the area you typed above.'
                      : 'No location added. Your job still posts with your area; providers will not see a distance.'}
                  </p>
                )}

                <div className="space-y-2">
                  <div className="flex items-baseline justify-between gap-3">
                    <span className="text-sm font-medium text-ink">Photos (up to {MAX_PHOTOS})</span>
                    <span className="text-sm tabular-nums text-ink-muted">
                      {files.length} of {MAX_PHOTOS} added
                    </span>
                  </div>

                  <div className="grid grid-cols-4 gap-2" role="group" aria-label="Photos">
                    {Array.from({ length: MAX_PHOTOS }, (_, i) => {
                      const url = previews[i]
                      return url ? (
                        <div key={url} className="relative aspect-square">
                          <img
                            src={url}
                            alt={`Photo ${i + 1}`}
                            className="size-full rounded-md border border-line object-cover"
                          />
                          <button
                            type="button"
                            onClick={() => removeFile(i)}
                            aria-label={`Remove photo ${i + 1}`}
                            className="absolute -right-1.5 -top-1.5 flex size-12 items-start justify-end"
                          >
                            <span className="grid size-6 place-items-center rounded-full bg-ink text-white">
                              <X className="size-3.5" aria-hidden="true" />
                            </span>
                          </button>
                        </div>
                      ) : createdJobId ? null : (
                        <button
                          key={`empty-${i}`}
                          type="button"
                          onClick={() => inputRef.current?.click()}
                          aria-label="Add photo"
                          className="flex aspect-square items-center justify-center rounded-md border border-dashed border-control bg-surface text-ink-muted transition-colors duration-150 hover:bg-canvas"
                        >
                          <Plus className="size-6" aria-hidden="true" />
                        </button>
                      )
                    })}
                  </div>

                  <p className="text-sm text-ink-muted">JPG, PNG or WebP. 5 MB each.</p>

                  <input
                    ref={inputRef}
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    multiple
                    className="hidden"
                    onChange={onPick}
                  />
                </div>
              </div>
            )}

            {step === 2 && (
              <div className="space-y-4" role="group" aria-label="Review and confirm">
                <div className="space-y-1 rounded-md border border-line bg-surface-soft p-3 text-sm">
                  <dl className="divide-y divide-line">
                    <SummaryRow label="Trade">
                      {form.trade
                        ? TRADES.find((t) => t.value === form.trade)?.label ?? form.trade
                        : '\u2014'}
                    </SummaryRow>
                    <SummaryRow label="Job" onChange={() => goToStep(0)}>
                      {form.title.trim() || '\u2014'}
                    </SummaryRow>
                    <SummaryRow label="Problem">{form.description.trim() || '\u2014'}</SummaryRow>
                    <SummaryRow label="Suburb" onChange={() => goToStep(1)}>
                      {form.area.trim() || '\u2014'}
                    </SummaryRow>
                    <SummaryRow label="Address">
                      {form.streetAddress.trim() || 'Not added'}
                    </SummaryRow>
                    <SummaryRow label="Location">
                      {coords ? 'Added (about 1 km wide)' : 'Not added'}
                    </SummaryRow>
                    <SummaryRow label="Photos" onChange={() => goToStep(1)}>
                      <span className="tabular-nums">{photoCount}</span> of {MAX_PHOTOS}
                    </SummaryRow>
                  </dl>
                </div>

                {error && <Alert>{error}</Alert>}

                {createdJobId && (
                  <Alert>
                    Your job is posted, but the photos didn't all upload.
                    {uploadError ? ` ${uploadError}` : ''} Retry below, or continue without them.
                  </Alert>
                )}
                {uploadError && !createdJobId && <Alert>{uploadError}</Alert>}

                {createdJobId ? (
                  <div className="grid gap-3 sm:grid-cols-2">
                    <Button type="submit" aria-busy={saving}>
                      {saving ? 'Uploading...' : 'Retry photo upload'}
                    </Button>
                    <Button type="button" variant="secondary" onClick={skipPhotos}>
                      Continue without photos
                    </Button>
                  </div>
                ) : (
                  <Button type="submit" className="w-full" aria-busy={saving}>
                    {saving ? 'Posting...' : 'Post job'}
                  </Button>
                )}
              </div>
            )}

            {stepError && <Alert>{stepError}</Alert>}

            {step < STEPS.length - 1 && (
              <div className="grid gap-3 sm:grid-cols-2">
                {step > 0 && (
                  <Button type="button" variant="secondary" onClick={() => goToStep(step - 1)}>
                    Back
                  </Button>
                )}
                <Button type="submit" className={step > 0 ? '' : 'w-full sm:col-span-2'}>
                  {step === 0 ? 'Continue to schedule' : 'Review booking'}
                </Button>
              </div>
            )}
            {step === STEPS.length - 1 && !createdJobId && (
              <Button
                type="button"
                variant="secondary"
                className="w-full"
                onClick={() => goToStep(step - 1)}
              >
                Back
              </Button>
            )}
          </form>
        </div>
      </Card>
    </section>
  )
}
