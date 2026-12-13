// Resilience cache for CMS content.
// Keeps last-known published content in memory + sessionStorage so the site can
// serve stale content when the backend is unreachable, never a draft.

type StoredPage = { slug: string; data: unknown; fetchedAt: number }

const MEMORY_TTL_MS = 5 * 60 * 1000 // 5 minutes
const SESSION_KEY = 'school-os-public:pages'

const memoryCache = new Map<string, { data: unknown; expiresAt: number }>()

function readSessionCache(): Map<string, StoredPage> {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY)
    if (!raw) return new Map()
    const parsed = JSON.parse(raw) as StoredPage[]
    return new Map(parsed.map((p) => [p.slug, p]))
  } catch {
    return new Map()
  }
}

function writeSessionCache(entries: Map<string, StoredPage>) {
  try {
    sessionStorage.setItem(SESSION_KEY, JSON.stringify([...entries.values()]))
  } catch {
    // sessionStorage may be unavailable/quota-exceeded in some environments.
  }
}

const sessionCache = readSessionCache()

export const contentCache = {
  get(slug: string): unknown | null {
    const mem = memoryCache.get(slug)
    if (mem && mem.expiresAt > Date.now()) return mem.data
    const sess = sessionCache.get(slug)
    if (sess && Date.now() - sess.fetchedAt < MEMORY_TTL_MS) {
      memoryCache.set(slug, { data: sess.data, expiresAt: Date.now() + MEMORY_TTL_MS })
      return sess.data
    }
    return null
  },

  set(slug: string, data: unknown) {
    const expiresAt = Date.now() + MEMORY_TTL_MS
    memoryCache.set(slug, { data, expiresAt })
    sessionCache.set(slug, { slug, data, fetchedAt: Date.now() })
    writeSessionCache(sessionCache)
  },

  invalidate(slug: string) {
    memoryCache.delete(slug)
    sessionCache.delete(slug)
    writeSessionCache(sessionCache)
  },
}
