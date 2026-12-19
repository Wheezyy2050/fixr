export function getToken() {
  return sessionStorage.getItem('fixr_token')
}

export function setToken(token) {
  if (token) sessionStorage.setItem('fixr_token', token)
  else sessionStorage.removeItem('fixr_token')
}

/* Logs the person out and shows a clear message on the login screen. */
function expireSession() {
  setToken(null)
  sessionStorage.setItem('fixr_notice', 'Your session expired. Log in again.')
  window.location.reload()
}

export async function api(path, { method = 'GET', body } = {}) {
  const token = getToken()
  const isForm = body instanceof FormData
  const res = await fetch(`/api${path}`, {
    method,
    headers: {
      ...(body && !isForm ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? (isForm ? body : JSON.stringify(body)) : undefined,
  })

  if (res.status === 401 && token && !path.startsWith('/auth/')) {
    expireSession()
  }

  const data = await res.json().catch(() => null)
  if (!res.ok) {
    const error = new Error(`Request failed (${res.status})`)
    error.status = res.status
    throw error
  }
  return data
}

/* Opens a protected file (an ID document, say) in a new tab. */
export async function openFile(path) {
  const win = window.open('', '_blank')
  try {
    const token = getToken()
    const res = await fetch(`/api${path}`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    })
    if (res.status === 401 && token) {
      win?.close()
      expireSession()
    }
    if (!res.ok) throw new Error(`Request failed (${res.status})`)
    const blob = await res.blob()
    win.location.href = URL.createObjectURL(blob)
  } catch (err) {
    win?.close()
    throw err
  }
}