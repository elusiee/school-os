import { SLUG_PATTERN, slugify } from './schemas'

/**
 * Turns whatever a person types or pastes into a school address (the "slug").
 * Accepts "St. Mary's College", "st-marys-college", "/st-marys-college/login",
 * or a whole sign-in link such as "https://app.example.com/st-marys-college/login".
 * Returns '' when nothing usable is left.
 */
export function parseSchoolAddress(input: string): string {
  let s = input.trim()
  if (!s) return ''
  const looksLikeLink = /^[a-z][a-z0-9+.-]*:\/\//i.test(s)
  if (looksLikeLink || s.includes('/')) {
    s = s.replace(/^[a-z][a-z0-9+.-]*:\/\//i, '')
    const parts = s.split(/[/?#]/)
    // "host.example.com/slug/login": the first part is the host, not the school.
    const hasHost = looksLikeLink || /[.:]/.test(parts[0] ?? '')
    s = (hasHost ? parts.slice(1) : parts).find((p) => p.length > 0) ?? ''
  }
  const slug = slugify(s)
  return SLUG_PATTERN.test(slug) ? slug : ''
}

/** "st-marys-college" -> "St Marys College" */
export const schoolDisplayName = (slug: string) => slug.split('-').map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ')

const KEY = 'aula:schools'
const MAX = 5

/** Schools this browser has signed in to, most recent first. Only addresses are kept, never anything private. */
export function readRecentSchools(): string[] {
  try {
    const raw = JSON.parse(window.localStorage.getItem(KEY) ?? '[]') as unknown
    if (!Array.isArray(raw)) return []
    return raw.filter((x): x is string => typeof x === 'string' && SLUG_PATTERN.test(x)).map((x) => x.toLowerCase()).slice(0, MAX)
  } catch { return [] }
}

function write(list: string[]) {
  try { window.localStorage.setItem(KEY, JSON.stringify(list.slice(0, MAX))) } catch { /* private mode: nothing to remember */ }
}

export function rememberSchool(slug: string) {
  const s = slug.toLowerCase()
  if (!SLUG_PATTERN.test(s)) return
  const list = readRecentSchools()
  if (list[0] === s) return
  write([s, ...list.filter((x) => x !== s)])
}

export function forgetSchool(slug: string) {
  write(readRecentSchools().filter((x) => x !== slug.toLowerCase()))
}
