export interface StoredAdminProfile {
  id: string
  email: string
  firstName: string
  lastName: string
}

export interface StoredAdminSession {
  refreshToken: string
  profile: StoredAdminProfile
  assignments?: any[]
}

const STORAGE_KEY = 'aula_admin_session'

let inMemoryAccessToken: string | null = null

export const tokens = {
  getAccess(): string | null {
    return inMemoryAccessToken
  },

  setAccess(token: string | null) {
    inMemoryAccessToken = token
  },

  clearAccess() {
    inMemoryAccessToken = null
  },

  readSession(): StoredAdminSession | null {
    try {
      const raw = localStorage.getItem(STORAGE_KEY)
      if (!raw) return null
      const parsed = JSON.parse(raw) as StoredAdminSession
      if (!parsed?.refreshToken || !parsed?.profile?.id) return null
      return parsed
    } catch {
      return null
    }
  },

  saveSession(session: StoredAdminSession) {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(session))
    } catch {
      // storage unavailable / quota exceeded
    }
  },

  clearSession() {
    try {
      localStorage.removeItem(STORAGE_KEY)
    } catch {
      // ignore
    }
    this.clearAccess()
  },
}

