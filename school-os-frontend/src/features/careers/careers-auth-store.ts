import { create } from 'zustand'
import { normalizeError, ApiError } from '@/lib/api/errors'
import {
  careersLogin,
  careersLogout,
  careersMe,
  careersRefresh,
  type CareerCandidateProfile,
} from './careers-api'

const STORAGE_KEY = 'careers.auth.session'

type Stored = { accessToken: string; refreshToken: string; candidate: CareerCandidateProfile }

function readStored(): Stored | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Stored
    if (!parsed?.accessToken || !parsed?.refreshToken || !parsed?.candidate?.candidateId) return null
    return parsed
  } catch {
    return null
  }
}

function writeStored(value: Stored | null) {
  if (!value) localStorage.removeItem(STORAGE_KEY)
  else localStorage.setItem(STORAGE_KEY, JSON.stringify(value))
}

export type CareersAuthStatus = 'idle' | 'restoring' | 'authenticated' | 'anonymous' | 'error'

interface CareersAuthState {
  status: CareersAuthStatus
  candidate: CareerCandidateProfile | null
  accessToken: string | null
  error: string | null
  login: (email: string, password: string) => Promise<void>
  restore: () => Promise<void>
  logout: () => Promise<void>
  clearError: () => void
}

export const useCareersAuth = create<CareersAuthState>((set, get) => ({
  status: 'idle',
  candidate: null,
  accessToken: null,
  error: null,

  clearError() { set({ error: null }) },

  async login(email, password) {
    set({ error: null })
    try {
      const res = await careersLogin({ email, password })
      const stored: Stored = { accessToken: res.accessToken, refreshToken: res.refreshToken, candidate: res.candidate }
      writeStored(stored)
      set({ status: 'authenticated', candidate: res.candidate, accessToken: res.accessToken, error: null })
    } catch (e) {
      const err = normalizeError(e)
      set({ error: err.message, status: 'anonymous', candidate: null, accessToken: null })
      throw err
    }
  },

  async restore() {
    if (get().status === 'restoring') return
    const stored = readStored()
    if (!stored) { set({ status: 'anonymous', candidate: null, accessToken: null }); return }
    set({ status: 'restoring', error: null })
    try {
      // try /me with current access token
      const me = await careersMe(stored.accessToken)
      writeStored({ ...stored, candidate: me })
      set({ status: 'authenticated', candidate: me, accessToken: stored.accessToken, error: null })
    } catch (e) {
      const err = normalizeError(e)
      if (err.kind === 'unauthorized' || err.kind === 'forbidden') {
        try {
          const refreshed = await careersRefresh(stored.refreshToken)
          const next: Stored = { accessToken: refreshed.accessToken, refreshToken: refreshed.refreshToken, candidate: refreshed.candidate }
          writeStored(next)
          set({ status: 'authenticated', candidate: refreshed.candidate, accessToken: refreshed.accessToken, error: null })
          return
        } catch {
          writeStored(null)
          set({ status: 'anonymous', candidate: null, accessToken: null, error: null })
          return
        }
      }
      set({ status: 'error', error: err.message, candidate: stored.candidate, accessToken: stored.accessToken })
    }
  },

  async logout() {
    const stored = readStored()
    try { await careersLogout(stored?.refreshToken) } catch { /* local logout must succeed */ }
    writeStored(null)
    set({ status: 'anonymous', candidate: null, accessToken: null, error: null })
  },
}))

export function getCareersAccessToken(): string | null {
  return readStored()?.accessToken ?? null
}
