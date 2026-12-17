import axios, { type AxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios'
import { config } from '@/lib/config'
import { tokens } from '@/lib/auth/tokens'
import { scope } from '@/lib/tenant/scope'
import { ApiError, normalizeError } from './errors'
import { serializeParams } from './params'

/** Endpoints that never carry a token or branch (the user is not signed in yet). */
const PUBLIC_PATHS = ['/auth/login', '/auth/2fa/login', '/auth/register', '/auth/resend-verification', '/auth/refresh-token', '/auth/forgot-password', '/auth/reset-password', '/auth/branding/', '/auth/school-discovery/', '/public/']
const MUTATING = new Set(['post', 'put', 'patch'])

/**
 * Signed-in 2FA checks answer 401 for a wrong code, not for an expired session.
 * They must not refresh or sign the user out over a typo.
 */
const SECOND_FACTOR_PATHS = ['/auth/2fa/confirm', '/auth/2fa/disable', '/auth/2fa/recovery-codes']

/** Creating a school happens before the school exists, so this call has no school in its path. */
const TENANTLESS_PATHS = ['/auth/register', '/auth/school-discovery']
/**
 * Global public endpoints that are mounted without a school slug (e.g. /api/v1/public/config).
 * Tenant-scoped public pages (timetable/assessments, etc.) still start with /public/ so they
 * count as PUBLIC_PATHS (no auth header), but they MUST keep the school slug in the base URL.
 */
const TENANTLESS_PUBLIC_PREFIXES = ['/public/config', '/public/legal', '/public/billing', '/public/schools/resolve']
const isTenantless = (url?: string) =>
  !!url && (TENANTLESS_PATHS.some((p) => url.startsWith(p)) || TENANTLESS_PUBLIC_PREFIXES.some((p) => url.startsWith(p)))

const isPublic = (url?: string) => !!url && PUBLIC_PATHS.some((p) => url.startsWith(p))
const isSecondFactorCheck = (url?: string) => !!url && SECOND_FACTOR_PATHS.some((p) => url.startsWith(p))

/** The client tells the app when a session cannot be recovered. The auth store listens. */
export const sessionHooks: { onSessionExpired: () => void } = { onSessionExpired: () => {} }

interface Retriable extends InternalAxiosRequestConfig {
  _retried?: boolean
}

let refreshing: Promise<string> | null = null

/** One refresh at a time. Parallel 401s all wait for the same promise. */
export function refreshAccessToken(): Promise<string> {
  if (!refreshing) {
    refreshing = doRefresh().finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

async function doRefresh(): Promise<string> {
  const slug = scope.getSlug()
  const session = slug ? tokens.readSession(slug) : null
  if (!slug || !session) throw new ApiError({ message: 'No session to refresh.', status: 401, kind: 'unauthorized' })
  try {
    // Plain axios on purpose: this call must not pass through the 401 interceptor below.
    const res = await axios.post<{ accessToken?: string }>(
      `${config.apiBaseUrl}/${encodeURIComponent(slug)}/api/v1/auth/refresh-token`,
      { refreshToken: session.refreshToken },
    )
    const next = res.data?.accessToken
    if (!next) throw new ApiError({ message: 'Refresh returned no token.', status: 401, kind: 'unauthorized' })
    if (scope.getSlug() !== slug) throw new ApiError({ message: 'School changed during refresh.', kind: 'cancelled' })
    tokens.setAccess(next, slug)
    return next
  } catch (e) {
    throw normalizeError(e)
  }
}

export function createApiClient(): AxiosInstance {
  const client = axios.create({ timeout: 30_000, paramsSerializer: { serialize: serializeParams } })

  client.interceptors.request.use((cfg) => {
    const slug = scope.getSlug()
    if (isTenantless(cfg.url)) {
      cfg.baseURL = `${config.apiBaseUrl}/api/v1`
    } else {
      if (!slug) throw new ApiError({ message: 'No school selected.', kind: 'unknown' })
      cfg.baseURL = `${config.apiBaseUrl}/${encodeURIComponent(slug)}/api/v1`
    }
    if (slug && !isPublic(cfg.url)) {
      if (tokens.accessBelongsTo(slug)) {
        const token = tokens.getAccess(slug)
        if (token) cfg.headers.set('Authorization', `Bearer ${token}`)
      }
      const branch = scope.getBranchId()
      // All Campuses is an explicit recruitment choice: never send a branch header with it.
      const recruitmentScope = scope.getRecruitmentScope()
      const isRecruitmentRequest = String(cfg.url ?? '').includes('/careers/recruitment/')
      if (branch && !(isRecruitmentRequest && recruitmentScope === 'ALL_CAMPUSES')) {
        cfg.headers.set('X-Active-Branch', branch)
      }
      if (isRecruitmentRequest) cfg.headers.set('X-Recruitment-Scope', recruitmentScope)
    }
    if (MUTATING.has((cfg.method ?? 'get').toLowerCase()) && !cfg.headers.has('X-Idempotency-Key')) {
      cfg.headers.set('X-Idempotency-Key', crypto.randomUUID())
    }
    return cfg
  })

  client.interceptors.response.use(
    (res) => res,
    async (error: AxiosError) => {
      const cfg = error.config as Retriable | undefined
      if (error.response?.status === 401 && cfg && !cfg._retried && !isPublic(cfg.url) && !isSecondFactorCheck(cfg.url)) {
        cfg._retried = true
        const currentSlug = scope.getSlug()
        const isImpersonating = currentSlug ? !!tokens.getImpersonation(currentSlug) : false
        if (isImpersonating) {
          sessionHooks.onSessionExpired()
          throw normalizeError(error)
        }
        try {
          await refreshAccessToken()
          return await client.request(cfg)
        } catch (retryError) {
          const normalized = normalizeError(retryError)
          // A flaky network during refresh must not log people out. Only a real auth failure does.
          if (normalized.kind === 'unauthorized' || normalized.kind === 'forbidden') sessionHooks.onSessionExpired()
          throw normalized
        }
      }
      if (error.response?.status === 401 && !isPublic(cfg?.url) && !isSecondFactorCheck(cfg?.url)) sessionHooks.onSessionExpired()
      throw normalizeError(error)
    },
  )
  return client
}

export const api = createApiClient()
