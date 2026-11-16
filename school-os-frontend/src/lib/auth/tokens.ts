/**
 * ALL token handling lives in this file.
 *
 * Strategy (the backend returns tokens in the response body, so HttpOnly cookies are not possible
 * without a backend change):
 *  - access token: memory only. Gone on reload, so an XSS cannot read it from storage later.
 *  - refresh token: sessionStorage, per school. Survives reload in the same tab, dies with the tab.
 *    localStorage would survive browser restarts but is readable by any script for far longer.
 *  - profile (name, email): sessionStorage next to the refresh token, because the refresh response
 *    does not include it. Cleared on sign-out. Never logged.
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

let accessToken: string | null = null
let accessTokenSlug: string | null = null

const key = (slug: string) => `aula:${slug}:session`

function storage(): Storage | null {
  try {
    return typeof window === 'undefined' ? null : window.sessionStorage
  } catch {
    return null
  }
}

export const tokens = {
  getAccess: () => accessToken,
  setAccess(token: string, slug: string) {
    accessToken = token
    accessTokenSlug = slug
  },
  accessBelongsTo: (slug: string) => accessToken !== null && accessTokenSlug === slug,
  clearAccess() {
    accessToken = null
    accessTokenSlug = null
  },
  readSession(slug: string): StoredSession | null {
    try {
      const raw = storage()?.getItem(key(slug))
      if (!raw) return null
      const parsed = JSON.parse(raw) as StoredSession
      return parsed?.refreshToken && parsed?.profile?.id ? parsed : null
    } catch {
      return null
    }
  },
  saveSession(slug: string, session: StoredSession) {
    try {
      storage()?.setItem(key(slug), JSON.stringify(session))
    } catch {
      /* storage unavailable: the session simply will not survive a reload */
    }
  },
  clearSession(slug: string) {
    try {
      storage()?.removeItem(key(slug))
    } catch {
      /* ignore */
    }
  },
}
