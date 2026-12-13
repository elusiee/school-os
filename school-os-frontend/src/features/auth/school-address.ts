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

export interface RememberedDiscoveredSchool {
  schoolId: string
  schoolSlug: string
  schoolName: string
  logoUrl: string
}

export interface RememberedDiscovery {
  email: string
  schools: RememberedDiscoveredSchool[]
  verifiedAt: string
}

const DISCOVERY_KEY = 'aula:discovery'

function normalizeEmail(email: string) {
  return email.trim().toLowerCase()
}

export function readRememberedDiscovery(email: string): RememberedDiscovery | null {
  try {
    const raw = JSON.parse(window.localStorage.getItem(DISCOVERY_KEY) ?? 'null') as unknown
    if (!raw || typeof raw !== 'object') return null
    const r = raw as Record<string, unknown>
    if (typeof r.email !== 'string' || normalizeEmail(r.email) !== normalizeEmail(email)) return null
    if (!Array.isArray(r.schools)) return null
    const schools = r.schools
      .filter((x): x is Record<string, unknown> => !!x && typeof x === 'object')
      .map((x) => ({
        schoolId: typeof x.schoolId === 'string' ? x.schoolId : '',
        schoolSlug: typeof x.schoolSlug === 'string' ? x.schoolSlug.toLowerCase() : '',
        schoolName: typeof x.schoolName === 'string' ? x.schoolName : '',
        logoUrl: typeof x.logoUrl === 'string' ? x.logoUrl : '',
      }))
      .filter((s) => SLUG_PATTERN.test(s.schoolSlug) && s.schoolName)
    return { email: normalizeEmail(r.email), schools, verifiedAt: typeof r.verifiedAt === 'string' ? r.verifiedAt : '' }
  } catch {
    return null
  }
}

export function saveRememberedDiscovery(email: string, schools: RememberedDiscoveredSchool[]) {
  try {
    const value: RememberedDiscovery = {
      email: normalizeEmail(email),
      schools: schools
        .filter((s) => SLUG_PATTERN.test(s.schoolSlug.toLowerCase()) && s.schoolName)
        .map((s) => ({ schoolId: s.schoolId, schoolSlug: s.schoolSlug.toLowerCase(), schoolName: s.schoolName, logoUrl: s.logoUrl || '' })),
      verifiedAt: new Date().toISOString(),
    }
    window.localStorage.setItem(DISCOVERY_KEY, JSON.stringify(value))
  } catch {
    /* private mode / storage unavailable */
  }
}

export function clearRememberedDiscovery() {
  try { window.localStorage.removeItem(DISCOVERY_KEY) } catch { /* ignore */ }
}
