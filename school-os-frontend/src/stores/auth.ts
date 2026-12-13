import { create } from 'zustand'
import { tokens, type StoredProfile } from '@/lib/auth/tokens'
import { sessionHooks, refreshAccessToken } from '@/lib/api/client'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { scope } from '@/lib/tenant/scope'
import { login as loginRequest, logout as logoutRequest, getCurrentUserInfo } from '@/lib/api/generated/endpoints/auth-controller/auth-controller'
import type { AuthorizationAssignment } from '@/lib/api/generated/model'
import { bootstrapClient } from '@/lib/api/query-client'
import { completeTwoFactorLogin as completeTwoFactorLoginRequest, type LoginResult } from '@/lib/api/two-factor'
import { apiRequest } from '@/lib/api/mutator'

export type AuthStatus = 'idle' | 'restoring' | 'authenticated' | 'anonymous' | 'error'

/** Held in memory only: the opaque challenge must never become a stored session or a Bearer token. */
export interface TwoFactorChallengeState {
  challengeToken: string
  /** Epoch milliseconds; the server issues a 5 minute window. */
  expiresAt: number
}

interface AuthState {
  status: AuthStatus
  tenantSlug: string | null
  user: StoredProfile | null
  organizationId: string | null
  assignments: AuthorizationAssignment[]
  error: ApiError | null
  /** Set when the password step succeeded but the account needs a second factor. */
  twoFactor: TwoFactorChallengeState | null
  switchTenant: (slug: string) => void
  login: (email: string, password: string, recaptchaToken?: string) => Promise<void>
  completeTwoFactorLogin: (code: string) => Promise<void>
  cancelTwoFactor: () => void
  restore: () => Promise<void>
  /** Re-read /auth/me so recent role edits show up without signing out. */
  refreshAssignments: () => Promise<void>
  selfAssignParent: () => Promise<void>
  logout: () => Promise<void>
  expire: () => void
  endImpersonation: () => void
  expireNormalSessionOnly: () => void
}

const blank = { user: null, organizationId: null, assignments: [] as AuthorizationAssignment[], error: null, twoFactor: null as TwoFactorChallengeState | null }

const CHALLENGE_TTL_FALLBACK_SECONDS = 300

/** The token pair is only usable when the server sent both tokens and a user. */
function sessionPatch(res: LoginResult, fallbackEmail: string) {
  if (!res.accessToken || !res.refreshToken || !res.user?.id) return null
  const profile: StoredProfile = {
    id: res.user.id,
    email: res.user.email ?? fallbackEmail,
    firstName: res.user.firstName ?? '',
    lastName: res.user.lastName ?? '',
  }
  return {
    profile,
    patch: {
      status: 'authenticated' as const,
      user: profile,
      organizationId: res.user.organizationId ?? null,
      assignments: (res.user.assignments as AuthorizationAssignment[] | undefined) ?? [],
      error: null,
      twoFactor: null as TwoFactorChallengeState | null,
    },
  }
}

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
    // A fresh password attempt replaces any challenge left over from an earlier try.
    if (get().twoFactor) set({ twoFactor: null })
    const res = (await loginRequest({ email, password, ...(recaptchaToken ? { recaptchaToken } : {}) })) as LoginResult

    if (res.requiresTwoFactor) {
      if (!res.challengeToken) {
        throw new ApiError({ message: 'The server did not send a verification challenge.', kind: 'server' })
      }
      const ttl = typeof res.expiresIn === 'number' && res.expiresIn > 0 ? res.expiresIn : CHALLENGE_TTL_FALLBACK_SECONDS
      set({
        status: 'anonymous',
        ...blank,
        twoFactor: { challengeToken: res.challengeToken, expiresAt: Date.now() + ttl * 1000 },
      })
      return
    }

    const session = sessionPatch(res, email)
    if (!session) throw new ApiError({ message: 'The server returned an incomplete sign-in response.', kind: 'server' })
    tokens.setAccess(res.accessToken!, slug)
    tokens.saveSession(slug, { refreshToken: res.refreshToken!, profile: session.profile })
    set(session.patch)
  },

  /** Second login step. The challenge is opaque and single-use; it never becomes a session token. */
  async completeTwoFactorLogin(code) {
    const slug = get().tenantSlug
    const challenge = get().twoFactor
    if (!slug) throw new ApiError({ message: 'No school selected.', kind: 'unknown' })
    if (!challenge) throw new ApiError({ message: 'Your verification session has ended. Sign in again.', status: 401, kind: 'unauthorized' })
    if (challenge.expiresAt <= Date.now()) {
      set({ twoFactor: null })
      throw new ApiError({ message: 'That verification session expired. Sign in again.', status: 401, kind: 'unauthorized' })
    }

    try {
      const res = (await completeTwoFactorLoginRequest(challenge.challengeToken, code)) as LoginResult
      const session = sessionPatch(res, '')
      if (!session) throw new ApiError({ message: 'The server returned an incomplete sign-in response.', kind: 'server' })
      tokens.setAccess(res.accessToken!, slug)
      tokens.saveSession(slug, { refreshToken: res.refreshToken!, profile: session.profile })
      set(session.patch)
    } catch (e) {
      const err = normalizeError(e)
      // 401 means a dead challenge (wrong code, too many tries or expiry); 429 means the limit was hit.
      // Both need a fresh password login. A network failure keeps the challenge so the user can retry.
      if (err.kind === 'unauthorized' || err.kind === 'rate_limited') set({ twoFactor: null })
      throw err
    }
  },

  cancelTwoFactor() {
    set({ twoFactor: null, error: null })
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

  async refreshAssignments() {
    const slug = get().tenantSlug
    if (!slug || get().status !== 'authenticated') return
    try {
      const me = await getCurrentUserInfo()
      if (get().tenantSlug !== slug) return
      set({ assignments: (me.assignments as AuthorizationAssignment[] | undefined) ?? [] })
    } catch {
      // Keep the assignments we already have; the next restore will try again.
    }
  },

  async selfAssignParent() {
    const slug = get().tenantSlug
    if (!slug) throw new ApiError({ message: 'No school selected.', kind: 'unknown' })
    await apiRequest({ url: '/auth/self-assign-parent', method: 'POST' })
    await get().refreshAssignments()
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

  /** Local sign-out: forget everything about this session (normal + impersonation). */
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
  /** End impersonation only (school app): clear impersonation + access, reset UI; never touch normal session in localStorage. */
  endImpersonation() {
    const slug = get().tenantSlug
    if (slug) {
      tokens.clearImpersonation(slug)
    }
    tokens.clearAccess()
    scope.setBranchId(null)
    bootstrapClient.clear()
    set({ status: 'anonymous', tenantSlug: slug, ...blank })
  },
  /** Cross-tab sync for normal session only: never touch impersonation state. */
  expireNormalSessionOnly() {
    const slug = get().tenantSlug
    if (slug) {
      tokens.clearSession(slug)
    }
    // If this tab has an active impersonation session for this slug, never disturb it.
    if (slug && tokens.getImpersonation(slug)?.token) {
      return
    }
    tokens.clearAccess()
    scope.setBranchId(null)
    bootstrapClient.clear()
    set({ status: 'anonymous', ...blank })
  },
}))

sessionHooks.onSessionExpired = () => useAuth.getState().expire()
