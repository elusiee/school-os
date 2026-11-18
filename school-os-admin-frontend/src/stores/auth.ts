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

export interface TwoFactorChallenge {
  challengeToken: string
  expiresAt: number
}

export type AdminLoginResult = Partial<AdminLoginResponse> & {
  requiresTwoFactor?: boolean
  challengeToken?: string
  expiresIn?: number
}

interface AuthState {
  status: AuthStatus
  user: StoredAdminProfile | null
  assignments: AdminAuthorizationAssignment[]
  twoFactor: TwoFactorChallenge | null
  error: ApiError | null
  login: (email: string, password: string) => Promise<void>
  completeTwoFactorLogin: (code: string) => Promise<void>
  cancelTwoFactor: () => void
  restore: () => Promise<void>
  logout: () => Promise<void>
  expire: () => void
}

const blank = {
  user: null,
  assignments: [] as AdminAuthorizationAssignment[],
  twoFactor: null as TwoFactorChallenge | null,
  error: null,
}

export const useAdminAuth = create<AuthState>((set, get) => ({
  status: 'idle',
  ...blank,

  async login(email, password) {
    if (get().twoFactor) set({ twoFactor: null })
    const res = await adminApi.post<AdminLoginResult>('/auth/login', {
      email,
      password,
    })
    const data = res.data

    if (data.requiresTwoFactor) {
      if (!data.challengeToken) {
        throw new ApiError({
          message: 'The platform server did not return a 2FA challenge token.',
          kind: 'server',
        })
      }
      const ttl = typeof data.expiresIn === 'number' && data.expiresIn > 0 ? data.expiresIn : 300
      set({
        status: 'anonymous',
        ...blank,
        twoFactor: {
          challengeToken: data.challengeToken,
          expiresAt: Date.now() + ttl * 1000,
        },
      })
      return
    }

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
      twoFactor: null,
      error: null,
    })
  },

  async completeTwoFactorLogin(code) {
    const challenge = get().twoFactor
    if (!challenge) {
      throw new ApiError({
        message: 'Your verification session has ended. Sign in again.',
        status: 401,
        kind: 'unauthorized',
      })
    }
    if (challenge.expiresAt <= Date.now()) {
      set({ twoFactor: null })
      throw new ApiError({
        message: 'That verification session expired. Sign in again.',
        status: 401,
        kind: 'unauthorized',
      })
    }

    try {
      const res = await adminApi.post<AdminLoginResponse>('/auth/2fa/login', {
        challengeToken: challenge.challengeToken,
        code: code.trim(),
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
        email: data.user.email ?? '',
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
        twoFactor: null,
        error: null,
      })
    } catch (e) {
      const err = normalizeError(e)
      if (err.kind === 'unauthorized' || err.kind === 'rate_limited') {
        set({ twoFactor: null })
      }
      throw err
    }
  },

  cancelTwoFactor() {
    set({ twoFactor: null, error: null })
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

