import { create } from 'zustand'
import { tokens, type StoredAdminProfile } from '@/lib/auth/tokens'
import { sessionHooks, refreshAccessToken } from '@/lib/api/client'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { adminApi } from '@/lib/api/client'
import { queryClient } from '@/lib/api/query-client'

export type AuthStatus = 'idle' | 'restoring' | 'authenticated' | 'anonymous' | 'error'

export interface PermissionView {
  id: string
  code: string
  description?: string
}

export interface AdminAuthorizationAssignment {
  roleId: string
  roleName: string
  roleCode: string
  permissions: PermissionView[]
}

export interface AdminLoginResponse {
  accessToken: string
  refreshToken: string
  user: {
    id: string
    email: string
    firstName: string
    lastName: string
    assignments: AdminAuthorizationAssignment[]
  }
}

interface AuthState {
  status: AuthStatus
  user: StoredAdminProfile | null
  assignments: AdminAuthorizationAssignment[]
  error: ApiError | null
  login: (email: string, password: string) => Promise<void>
  restore: () => Promise<void>
  logout: () => Promise<void>
  expire: () => void
}

const blank = {
  user: null,
  assignments: [] as AdminAuthorizationAssignment[],
  error: null,
}

export const useAdminAuth = create<AuthState>((set, get) => ({
  status: 'idle',
  ...blank,

  async login(email, password) {
    const res = await adminApi.post<AdminLoginResponse>('/auth/login', {
      email,
      password,
    })
    const data = res.data

    if (!data.accessToken || !data.refreshToken || !data.user?.id) {
      throw new ApiError({
        message: 'The platform server returned an incomplete sign-in response.',
        kind: 'server',
      })
    }

    const profile: StoredAdminProfile = {
      id: data.user.id,
      email: data.user.email ?? email,
      firstName: data.user.firstName ?? '',
      lastName: data.user.lastName ?? '',
    }

    const assignments = (data.user.assignments as any[]) ?? []

    tokens.setAccess(data.accessToken)
    tokens.saveSession({ refreshToken: data.refreshToken, profile, assignments })

    set({
      status: 'authenticated',
      user: profile,
      assignments,
      error: null,
    })
  },

  async restore() {
    if (get().status === 'restoring') return
    const session = tokens.readSession()
    if (!session) {
      return set({ status: 'anonymous', ...blank })
    }

    set({ status: 'restoring', error: null })
    try {
      await refreshAccessToken()
      const restoredAssignments = session.assignments ?? get().assignments ?? []
      set({
        status: 'authenticated',
        user: session.profile,
        assignments: restoredAssignments,
        error: null,
      })
    } catch (e) {
      const err = normalizeError(e)
      if (err.kind === 'unauthorized' || err.kind === 'forbidden' || err.kind === 'not_found') {
        tokens.clearSession()
        set({ status: 'anonymous', ...blank })
      } else {
        set({ status: 'error', error: err })
      }
    }
  },

  async logout() {
    const session = tokens.readSession()
    const refreshToken = session?.refreshToken
    try {
      if (refreshToken) {
        await adminApi.post('/auth/logout', { refreshToken })
      }
    } catch {
      // ignore network failures on logout
    } finally {
      tokens.clearSession()
      queryClient.clear()
      set({ status: 'anonymous', ...blank })
    }
  },

  expire() {
    tokens.clearSession()
    queryClient.clear()
    set({ status: 'anonymous', ...blank })
  },
}))

sessionHooks.onSessionExpired = () => {
  useAdminAuth.getState().expire()
}

