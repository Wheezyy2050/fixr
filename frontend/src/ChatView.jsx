import { useEffect, useRef, useState } from 'react'
import { ArrowLeft, ImagePlus, Send, X } from 'lucide-react'
import { api, apiUrl } from './api'
import { formatTime } from './format'
import { useDelayedLoading, usePolling } from './hooks'
import { ChatThreadSkeleton, LoadingRegion } from './Skeletons'
import { Alert, Button, IconButton, Textarea } from './ui'

const QUICK_REPLIES = {
  PROVIDER: ['On my way', 'ETA 15 mins', 'Need a photo'],
  CUSTOMER: ["I'm home", 'Photo sent', 'Thank you'],
}
const MAX_FILES = 3
const MAX_MB = 5
const ALLOWED = ['image/jpeg', 'image/png', 'image/webp']

function Bubble({ message, status }) {
  const mine = message.mine
  return (
    <div className={mine ? 'ml-auto max-w-[85%]' : 'mr-auto max-w-[85%]'}>
      <div
        className={`px-4 py-2.5 ${
          mine
            ? 'rounded-[12px] rounded-br-[4px] bg-ink text-white'
            : 'rounded-[16px] rounded-bl-[6px] border border-line bg-surface text-ink'
        }`}
      >
        {message.body && (
          <p className="whitespace-pre-wrap break-words text-sm leading-6">{message.body}</p>
        )}
        {message.attachmentUrls.length > 0 && (
          <div className="mt-2 grid grid-cols-2 gap-2 first:mt-0">
            {message.attachmentUrls.map((url) => (
              <a key={url} href={apiUrl(url)} target="_blank" rel="noreferrer">
                <img
                  src={apiUrl(url)}
                  alt="Photo in this chat"
                  loading="lazy"
                  className="aspect-square w-full rounded-md object-cover"
                />
              </a>
            ))}
          </div>
        )}
        <p className={`mt-1 text-xs ${mine ? 'text-white/70' : 'text-ink-muted'}`}>
          {formatTime(message.createdAt)}
          {status && ` - ${status}`}
        </p>
      </div>
    </div>
  )
}

export default function ChatView({ jobId, providerId, role, onBack }) {
  const [conversation, setConversation] = useState(null)
  const [messages, setMessages] = useState([])
  const [hasMore, setHasMore] = useState(false)
  const [readUpTo, setReadUpTo] = useState(null)
  const [loading, setLoading] = useState(true)
  const [loadingOlder, setLoadingOlder] = useState(false)
  const [error, setError] = useState('')
  const [draft, setDraft] = useState('')
  const [files, setFiles] = useState([])
  const [sending, setSending] = useState(false)
  const [sendError, setSendError] = useState('')
  const bottomRef = useRef(null)
  const inputRef = useRef(null)
  const scrollNext = useRef(true)
  const showSkeleton = useDelayedLoading(loading)

  useEffect(() => {
    let cancelled = false
    api('/conversations', { method: 'POST', body: { jobId, providerId } })
      .then(async (c) => {
        const page = await api(`/conversations/${c.id}/messages?size=30`)
        if (cancelled) return
        setConversation(c)
        setMessages(page.items)
        setHasMore(page.hasMore)
        setReadUpTo(page.readUpTo)
        api(`/conversations/${c.id}/read`, { method: 'POST' })
          .then(() => window.dispatchEvent(new CustomEvent('fixr:messages-read', {
            detail: { conversationId: c.id },
          })))
          .catch(() => null)
      })
      .catch(() => {
        if (!cancelled) setError("We couldn't open this chat. It may no longer be available.")
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [jobId, providerId])

  useEffect(() => {
    if (scrollNext.current) bottomRef.current?.scrollIntoView({ block: 'end' })
    scrollNext.current = true
  }, [messages.length])

  async function poll() {
    if (!conversation) return
    const after = messages.length ? messages[messages.length - 1].id : 0
    try {
      const page = await api(`/conversations/${conversation.id}/messages?after=${after}`)
      setReadUpTo(page.readUpTo)
      if (page.items.length > 0) {
        setMessages((prev) => [...prev, ...page.items.filter((m) => !prev.some((p) => p.id === m.id))])
        if (page.items.some((m) => !m.mine)) {
          api(`/conversations/${conversation.id}/read`, { method: 'POST' })
            .then(() => window.dispatchEvent(new CustomEvent('fixr:messages-read', {
              detail: { conversationId: conversation.id },
            })))
            .catch(() => null)
        }
      }
    } catch {
      /* Stay quiet. The next poll tries again. */
    }
  }

  usePolling(poll, 4000, Boolean(conversation) && !error)

  async function loadOlder() {
    if (loadingOlder || messages.length === 0) return
    setLoadingOlder(true)
    try {
      const page = await api(
        `/conversations/${conversation.id}/messages?before=${messages[0].id}&size=30`
      )
      scrollNext.current = false
      setMessages((prev) => [...page.items, ...prev])
      setHasMore(page.hasMore)
    } catch {
      setSendError("We couldn't load earlier messages. Try again.")
    } finally {
      setLoadingOlder(false)
    }
  }

  async function send(text, attachments) {
    if (sending || !conversation) return false
    const body = text.trim()
    if (!body && attachments.length === 0) return false
    setSending(true)
    setSendError('')
    try {
      const data = new FormData()
      if (body) data.append('body', body)
      attachments.forEach((f) => data.append('files', f))
      const sent = await api(`/conversations/${conversation.id}/messages`, {
        method: 'POST',
        body: data,
      })
      scrollNext.current = true
      setMessages((prev) => (prev.some((m) => m.id === sent.id) ? prev : [...prev, sent]))
      return true
    } catch (err) {
      setSendError(
        err.status === 409
          ? 'This chat is read-only now.'
          : err.status === 400
            ? 'Add a message or a JPG, PNG, or WebP photo under 5 MB.'
            : "We couldn't send that. Try again."
      )
      return false
    } finally {
      setSending(false)
    }
  }

  async function submit(e) {
    e.preventDefault()
    if (await send(draft, files)) {
      setDraft('')
      setFiles([])
    }
  }

  function onPick(e) {
    const picked = Array.from(e.target.files)
    e.target.value = ''
    if (files.length + picked.length > MAX_FILES) {
      setSendError(`You can add up to ${MAX_FILES} photos.`)
      return
    }
    if (picked.some((f) => !ALLOWED.includes(f.type))) {
      setSendError('Use JPG, PNG, or WebP photos.')
      return
    }
    if (picked.some((f) => f.size > MAX_MB * 1024 * 1024)) {
      setSendError(`Each photo must be ${MAX_MB} MB or smaller.`)
      return
    }
    setSendError('')
    setFiles([...files, ...picked])
  }

  const lastMineId = [...messages].reverse().find((m) => m.mine)?.id

  return (
    <section className="space-y-4">
      <div className="flex items-center gap-3">
        <IconButton label="Back" onClick={onBack}>
          <ArrowLeft className="size-5" aria-hidden="true" />
        </IconButton>
        <div className="min-w-0 flex-1">
          <h2 className="truncate text-lg font-bold tracking-tight">
            {conversation?.otherPartyName ?? 'Chat'}
          </h2>
          <p className="truncate text-sm text-ink-muted">{conversation?.jobTitle ?? ''}</p>
        </div>
      </div>

      {error ? (
        <Alert>{error}</Alert>
      ) : showSkeleton ? (
        <LoadingRegion label="Loading messages">
          <ChatThreadSkeleton />
        </LoadingRegion>
      ) : loading ? null : (
        <div className="space-y-3" role="log" aria-label="Messages">
          {hasMore && (
            <Button variant="secondary" className="w-full" onClick={loadOlder}>
              {loadingOlder ? 'Loading...' : 'Load earlier messages'}
            </Button>
          )}
          {messages.length === 0 && (
            <p className="py-6 text-center text-sm text-ink-muted">
              No messages yet. Say hello and ask about the job.
            </p>
          )}
          {messages.map((m) => (
            <Bubble
              key={m.id}
              message={m}
              status={
                m.id === lastMineId ? (readUpTo !== null && m.id <= readUpTo ? 'Read' : 'Sent') : ''
              }
            />
          ))}
          <div ref={bottomRef} />
        </div>
      )}

      {conversation &&
        (conversation.canSend ? (
          <div className="sticky bottom-0 z-10 -mx-4 space-y-2 border-t border-line bg-surface px-4 pb-[env(safe-area-inset-bottom)] pt-3 md:mx-0 md:rounded-md md:border md:pb-3">
            <div className="flex flex-wrap gap-2">
              {QUICK_REPLIES[role].map((text) => (
                <button
                  key={text}
                  type="button"
                  onClick={() => send(text, [])}
                  className="min-h-12 rounded-md border border-control bg-canvas px-4 text-sm text-ink transition-colors duration-150 hover:bg-surface"
                >
                  {text}
                </button>
              ))}
            </div>

            {files.length > 0 && (
              <ul className="space-y-1">
                {files.map((f, i) => (
                  <li key={`${f.name}-${i}`} className="flex items-center gap-2">
                    <span className="min-w-0 flex-1 truncate text-sm">{f.name}</span>
                    <IconButton
                      label="Remove photo"
                      onClick={() => setFiles(files.filter((_, j) => j !== i))}
                    >
                      <X className="size-5" aria-hidden="true" />
                    </IconButton>
                  </li>
                ))}
              </ul>
            )}

            {sendError && <Alert>{sendError}</Alert>}

            <form onSubmit={submit} className="flex items-end gap-2">
              <IconButton label="Add photo" onClick={() => inputRef.current?.click()}>
                <ImagePlus className="size-5" aria-hidden="true" />
              </IconButton>
              <input
                ref={inputRef}
                type="file"
                accept="image/jpeg,image/png,image/webp"
                multiple
                className="hidden"
                onChange={onPick}
              />
              <div className="min-w-0 flex-1">
                <Textarea
                  rows={1}
                  maxLength={2000}
                  value={draft}
                  aria-label="Message"
                  placeholder="Write a message"
                  className="resize-none"
                  onChange={(e) => setDraft(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && !e.shiftKey) {
                      e.preventDefault()
                      submit(e)
                    }
                  }}
                />
              </div>
              <Button type="submit" aria-label="Send message" aria-busy={sending} className="px-4">
                <Send className="size-5" aria-hidden="true" />
                <span className="hidden sm:inline">Send</span>
              </Button>
            </form>
          </div>
        ) : (
          <Alert tone="info">
            This chat is read-only. The request was declined or the job is closed.
          </Alert>
        ))}
    </section>
  )
}
