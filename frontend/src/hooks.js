import { useCallback, useEffect, useRef, useState } from 'react'
import { apiUrl, getToken } from './api'

const round2 = (n) => Math.round(n * 100) / 100

/* Shows a skeleton only after 100ms and keeps it up for at least 300ms, so fast loads never flash. */
export function useDelayedLoading(loading, delay = 100, minVisible = 300) {
  const [show, setShow] = useState(false)
  const shownAt = useRef(0)

  useEffect(() => {
    let timer
    if (loading) {
      timer = setTimeout(() => {
        shownAt.current = Date.now()
        setShow(true)
      }, delay)
    } else {
      const wait = shownAt.current
        ? Math.max(minVisible - (Date.now() - shownAt.current), 0)
        : 0
      timer = setTimeout(() => {
        shownAt.current = 0
        setShow(false)
      }, wait)
    }
    return () => clearTimeout(timer)
  }, [loading, delay, minVisible])

  return show
}

/*
 * Runs callback every intervalMs while enabled and the tab is visible.
 * Returning to the tab (focus / visibilitychange to visible) refreshes at
 * once via a 300ms debounce, so rapid tab switches coalesce into one call.
 * Intervals, listeners and the pending debounce are cleaned up on unmount.
 */
export function usePolling(callback, intervalMs, enabled = true) {
  const saved = useRef(callback)

  useEffect(() => {
    saved.current = callback
  })

  useEffect(() => {
    if (!enabled) return undefined
    let timer = null
    const run = () => {
      if (document.visibilityState === 'visible') saved.current()
    }
    const refreshSoon = () => {
      if (document.visibilityState !== 'visible') return
      clearTimeout(timer)
      timer = setTimeout(run, 300)
    }
    const onVisibility = () => {
      if (document.visibilityState === 'visible') refreshSoon()
    }
    const id = setInterval(run, intervalMs)
    document.addEventListener('visibilitychange', onVisibility)
    window.addEventListener('focus', refreshSoon)
    return () => {
      clearInterval(id)
      clearTimeout(timer)
      document.removeEventListener('visibilitychange', onVisibility)
      window.removeEventListener('focus', refreshSoon)
    }
  }, [intervalMs, enabled])
}

/* Asks the browser for a position. Resolves with rounded coordinates, or null. */
export function useGeolocation() {
  const [status, setStatus] = useState('idle')

  const request = useCallback(
    () =>
      new Promise((resolve) => {
        if (!('geolocation' in navigator)) {
          setStatus('unsupported')
          resolve(null)
          return
        }
        setStatus('asking')
        navigator.geolocation.getCurrentPosition(
          (pos) => {
            setStatus('granted')
            resolve({
              latitude: round2(pos.coords.latitude),
              longitude: round2(pos.coords.longitude),
            })
          },
          (err) => {
            setStatus(err.code === 1 ? 'denied' : 'error')
            resolve(null)
          },
          { enableHighAccuracy: false, timeout: 10000, maximumAge: 300000 }
        )
      }),
    []
  )

  return { status, request }
}

function parseChatHash() {
  const m = window.location.hash.match(/^#\/chat\/(\d+)\/(\d+)$/)
  return m ? { jobId: Number(m[1]), providerId: Number(m[2]) } : null
}

/* Keeps the open chat in the URL hash, so refresh and the back button work. */
export function useChatRoute() {
  const [route, setRoute] = useState(parseChatHash)

  useEffect(() => {
    const onChange = () => setRoute(parseChatHash())
    window.addEventListener('hashchange', onChange)
    return () => window.removeEventListener('hashchange', onChange)
  }, [])

  const open = useCallback((jobId, providerId) => {
    window.location.hash = `/chat/${jobId}/${providerId}`
  }, [])

  const close = useCallback(() => {
    window.location.hash = ''
  }, [])

  return { route, open, close }
}

/*
 * Protected images cannot use a plain <img src>: the browser would not send the
 * Bearer token. This fetches the bytes with the token and returns a blob URL,
 * revoked when the URL changes or the component unmounts.
 */
export function useAuthedImage(url) {
  const [state, setState] = useState({ url: null, src: '', error: false })

  useEffect(() => {
    if (!url) return undefined
    let cancelled = false
    let objectUrl = ''
    const controller = new AbortController()
    const token = getToken()

    fetch(apiUrl(url), {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
      signal: controller.signal,
    })
      .then((res) => {
        if (!res.ok) throw new Error(`Request failed (${res.status})`)
        return res.blob()
      })
      .then((blob) => {
        if (cancelled) return
        objectUrl = URL.createObjectURL(blob)
        setState({ url, src: objectUrl, error: false })
      })
      .catch((err) => {
        if (cancelled || err.name === 'AbortError') return
        setState({ url, src: '', error: true })
      })

    return () => {
      cancelled = true
      controller.abort()
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [url])

  /* While a new URL loads, report empty instead of showing the old image. */
  if (url && state.url === url) return { src: state.src, error: state.error }
  return { src: '', error: false }
}
