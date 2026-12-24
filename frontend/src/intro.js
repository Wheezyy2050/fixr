/* Startup intro bookkeeping. Once per browser tab session unless forced. */
export const INTRO_KEY = 'fixr_intro_seen'

export function introForced(search = window.location.search) {
  return new URLSearchParams(search).get('intro') === '1'
}

export function introPending({ hasToken = false, search = window.location.search } = {}) {
  if (introForced(search)) return true
  if (hasToken) return false
  return sessionStorage.getItem(INTRO_KEY) !== '1'
}

export function markIntroSeen() {
  sessionStorage.setItem(INTRO_KEY, '1')
}
