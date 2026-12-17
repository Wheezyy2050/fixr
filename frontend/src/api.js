export function getToken() {
  return sessionStorage.getItem('fixr_token')
}

export function setToken(token) {
  if (token) sessionStorage.setItem('fixr_token', token)
  else sessionStorage.removeItem('fixr_token')
}

export async function api(path, { method = 'GET', body } = {}) {
  const token = getToken()
  const res = await fetch(`/api${path}`, {
    method,
    headers: {
      ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  })

  const data = await res.json().catch(() => null)
  if (!res.ok) {
    const error = new Error(`Request failed (${res.status})`)
    error.status = res.status
    throw error
  }
  return data
}
