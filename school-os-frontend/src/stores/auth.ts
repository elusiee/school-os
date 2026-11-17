import { create } from 'zustand'
import { tokens, type StoredProfile } from '@/lib/auth/tokens'
import { sessionHooks, refreshAccessToken } from '@/lib/api/client'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { scope } from '@/lib/tenant/scope'
import { login as loginRequest, logout as logoutRequest, getCurrentUserInfo } from '@/lib/api/generated/endpoints/auth-controller/auth-controller'
import type { AuthorizationAssignment } from '@/lib/api/generated/model'
import { bootstrapClient } from '@/lib/api/query-client'

export type AuthStatus = 'idle' | 'restoring' | 'authenticated' | 'anonymous' | 'error'

interface AuthState {
  status: AuthStatus
  tenantSlug: string | null
  user: StoredProfile | null
  organizationId: string | null
  assignments: AuthorizationAssignment[]
  error: ApiError | null
  switchTenant: (slug: string) => void
  login: (email: string, password: string, recaptchaToken?: string) => Promise<void>
  restore: () => Promise<void>
  logout: () => Promise<void>
  expire: () => void
}

const blank = { user: null, organizationId: null, assignments: [] as AuthorizationAssignment[], error: null }

export const useAuth = create<AuthState>((set, get) => ({
  status: 'idle',
  tenantSlug: null,
  ...blank,

  /** Called synchronously when the school in the URL changes. A session never crosses schools. */
  switchTenant(slug) {
    if (get().tenantSlug === slug) return
    tokens.clearAccess()
    bootstrapClient.clear()
    set({ status: 'idle', tenantSlug: slug, ...blank })
  },

  async login(email, password, recaptchaToken) {
    const slug = get().tenantSlug
    if (!slug) throw new ApiError({ message: 'No school selected.', kind: 'unknown' })
    const res = await loginRequest({ email, password, ...(recaptchaToken ? { recaptchaToken } : {}) })
    if (!res.accessToken || !res.refreshToken || !res.user?.id) {
      throw new ApiError({ message: 'The server returned an incomplete sign-in response.', kind: 'server' })
    }
    const profile: StoredProfile = {
      id: res.user.id,
      email: res.user.email ?? email,
      firstName: res.user.firstName ?? '',
      lastName: res.user.lastName ?? '',
    }
    tokens.setAccess(res.accessToken, slug)
    tokens.saveSession(slug, { refreshToken: res.refreshToken, profile })
    set({
      status: 'authenticated',
      user: profile,
      organizationId: res.user.organizationId ?? null,
      assignments: (res.user.assignments as AuthorizationAssignment[] | undefined) ?? [],
      error: null,
    })
  },

  /** Rebuild the session after a page reload: refresh token -> new access token -> /auth/me. */
  async restore() {
    const slug = get().tenantSlug
    if (!slug || get().status === 'restoring') return

    // 1. Support active impersonation sessions without refresh tokens
    const imp = tokens.getImpersonation(slug)
    if (imp?.token) {
      set({ status: 'restoring', error: null })
      try {
        tokens.setAccess(imp.token, slug)
        const me = await getCurrentUserInfo()
        if (get().tenantSlug !== slug) return
        set({
          status: 'authenticated',
          user: imp.profile,
          organizationId: me.organizationId ?? null,
          assignments: (me.assignments as AuthorizationAssignment[] | undefined) ?? [],
          error: null,
        })
        return
      } catch (e) {
        tokens.clearImpersonation(slug)
        tokens.clearAccess()
        set({ status: 'anonymous', ...blank })
        return
      }
    }

    // 2. Standard user session
    const session = tokens.readSession(slug)
    if (!session) return set({ status: 'anonymous', ...blank })
    set({ status: 'restoring', error: null })
    try {
      await refreshAccessToken()
      const me = await getCurrentUserInfo()
      if (get().tenantSlug !== slug) return // school changed while we were waiting
      set({
        status: 'authenticated',
        user: session.profile,
        organizationId: me.organizationId ?? null,
        assignments: (me.assignments as AuthorizationAssignment[] | undefined) ?? [],
      })
    } catch (e) {
      const err = normalizeError(e)
      if (get().tenantSlug !== slug) return
      if (err.kind === 'unauthorized' || err.kind === 'forbidden' || err.kind === 'not_found') {
        tokens.clearSession(slug)
        tokens.clearAccess()
        set({ status: 'anonymous', ...blank })
      } else {
        set({ status: 'error', error: err }) // offline or server down: keep the session, offer retry
      }
    }
  },

  async logout() {
    const slug = get().tenantSlug
    const refreshToken = slug ? tokens.readSession(slug)?.refreshToken : undefined
    try {
      if (refreshToken) await logoutRequest({ refreshToken })
    } catch {
      /* signing out locally must never depend on the network */
    }
    get().expire()
  },

  /** Local sign-out: forget everything about this session. */
  expire() {
    const slug = get().tenantSlug
    if (slug) {
      tokens.clearSession(slug)
      tokens.clearImpersonation(slug)
    }
    tokens.clearAccess()
    scope.setBranchId(null)
    bootstrapClient.clear()
    set({ status: 'anonymous', ...blank })
  },
}))

sessionHooks.onSessionExpired = () => useAuth.getState().expire()
