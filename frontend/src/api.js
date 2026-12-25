const API_BASE = (import.meta.env.VITE_API_URL || '').replace(/\/+$/, '')

export function apiUrl(path) {
  if (!path) return path
  if (/^https?:\/\/|^blob:|^data:/i.test(path)) return path
  return `${API_BASE}${path.startsWith('/') ? path : `/${path}`}`
}
export function getToken() {
  return sessionStorage.getItem('fixr_token')
}

export function setToken(token) {
  if (token) sessionStorage.setItem('fixr_token', token)
  else sessionStorage.removeItem('fixr_token')
}

/* Logs the person out and shows a clear message on the login screen. */
export async function api(path, { method = 'GET', body } = {}) {
  const token = getToken()
  const isForm = body instanceof FormData
  const res = await fetch(apiUrl(`/api${path}`), {
    method,
    headers: {
      ...(body && !isForm ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? (isForm ? body : JSON.stringify(body)) : undefined,
  })

  /* Read the body once as text: 204 / empty responses resolve to null
   * instead of failing a res.json() parse on an empty body. */
  const text = await res.text().catch(() => '')
  let data = null
  if (text) {
    try {
      data = JSON.parse(text)
    } catch {
      data = { message: text.slice(0, 200) }
    }
  }
  if (!res.ok) {
    const error = new Error(data?.message || data?.error || `Request failed (${res.status})`)
    error.status = res.status
    error.body = data
    if (res.status === 401 && token) {
      setToken(null)
      window.dispatchEvent(new CustomEvent('fixr:session-expired'))
    }
    throw error
  }
  return data
}

/* Opens a protected file (an ID document, say) in a new tab. */
export async function openFile(path) {
  const win = window.open('', '_blank')
  try {
    const token = getToken()
    const res = await fetch(apiUrl(`/api${path}`), {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    })
    if (res.status === 401 && token) {
      win?.close()
      throw new Error('Request unauthorized')
    }
    if (!res.ok) throw new Error(`Request failed (${res.status})`)
    const blob = await res.blob()
    win.location.href = URL.createObjectURL(blob)
  } catch (err) {
    win?.close()
    throw err
  }
}

/*
 * Downloads a protected file instead of rendering it. Used for PDFs in the
 * verification vault so a hostile file is never opened inline.
 */
export async function downloadFile(path, filename) {
  const token = getToken()
  const res = await fetch(apiUrl(`/api${path}`), {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!res.ok) throw new Error(`Request failed (${res.status})`)
  const blob = await res.blob()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename || 'document'
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}