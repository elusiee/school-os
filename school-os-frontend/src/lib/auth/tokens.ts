/**
 * ALL token handling lives in this file.
 *
 * Strategy (backend returns tokens in the response body):
 *  - access token: memory only. Gone on reload/tab isolation is handled by storage rules below.
 *  - Normal school session (refresh token + profile): localStorage, per school key `aula:${slug}:session`.
 *    Enables cross-tab continuation for the same tenant. Cleared on sign-out/expiry/revocation.
 *  - Platform admin impersonation (school app): sessionStorage only (`aula:${slug}:impersonation`).
 *    Never moved to localStorage. Tab-scoped by design.
 */
export interface StoredProfile {
  id: string
  email: string
  firstName: string
  lastName: string
}

export interface StoredSession {
  refreshToken: string
  profile: StoredProfile
}

export interface ImpersonationSession {
  token: string
  slug: string
  profile: StoredProfile
  exp?: number
}

let accessToken: string | null = null
let accessTokenSlug: string | null = null

const key = (slug: string) => `aula:${slug}:session`
const impersonationKey = (slug: string) => `aula:${slug}:impersonation`

function sessionStorageStore(): Storage | null {
  try {
    return typeof window === 'undefined' ? null : window.sessionStorage
  } catch {
    return null
  }
}

function localStorageStore(): Storage | null {
  try {
    return typeof window === 'undefined' ? null : window.localStorage
  } catch {
    return null
  }
}

export const tokens = {
  getAccess: (slug?: string) => {
    if (accessToken) return accessToken
    const targetSlug = slug || accessTokenSlug
    if (targetSlug) {
      const imp = tokens.getImpersonation(targetSlug)
      if (imp?.token) {
        accessToken = imp.token
        accessTokenSlug = targetSlug
        return imp.token
      }
    }
    return null
  },
  setAccess(token: string, slug: string) {
    accessToken = token
    accessTokenSlug = slug
  },
  accessBelongsTo: (slug: string) => {
    if (accessToken !== null && accessTokenSlug === slug) return true
    const imp = tokens.getImpersonation(slug)
    if (imp?.token) {
      accessToken = imp.token
      accessTokenSlug = slug
      return true
    }
    return false
  },
  clearAccess() {
    accessToken = null
    accessTokenSlug = null
  },
  // Impersonation: sessionStorage only (tab-scoped, never localStorage).
  getImpersonation(slug: string): ImpersonationSession | null {
    try {
      const raw = sessionStorageStore()?.getItem(impersonationKey(slug))
      if (!raw) return null
      const parsed = JSON.parse(raw) as ImpersonationSession
      if (parsed?.exp && parsed.exp * 1000 <= Date.now()) {
        sessionStorageStore()?.removeItem(impersonationKey(slug))
        return null
      }
      return parsed?.token ? parsed : null
    } catch {
      return null
    }
  },
  setImpersonation(slug: string, session: ImpersonationSession) {
    try {
      sessionStorageStore()?.setItem(impersonationKey(slug), JSON.stringify(session))
    } catch {
      /* ignore */
    }
  },
  clearImpersonation(slug: string) {
    try {
      sessionStorageStore()?.removeItem(impersonationKey(slug))
    } catch {
      /* ignore */
    }
  },
  // Normal school session: localStorage (cross-tab). No automatic migration from sessionStorage
  // to avoid resurrecting a stale/revoked session after another tab logged out.
  readSession(slug: string): StoredSession | null {
    try {
      const raw = localStorageStore()?.getItem(key(slug))
      if (!raw) return null
      const parsed = JSON.parse(raw) as StoredSession
      return parsed?.refreshToken && parsed?.profile?.id ? parsed : null
    } catch {
      return null
    }
  },
  saveSession(slug: string, session: StoredSession) {
    try {
      localStorageStore()?.setItem(key(slug), JSON.stringify(session))
    } catch {
      /* storage unavailable: the session simply will not survive a reload */
    }
  },
  clearSession(slug: string) {
    try {
      localStorageStore()?.removeItem(key(slug))
    } catch {
      /* ignore */
    }
  },
}
