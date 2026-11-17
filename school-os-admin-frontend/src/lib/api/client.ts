import axios, { type AxiosError, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios'
import { config } from '@/lib/config'
import { tokens } from '@/lib/auth/tokens'
import { ApiError, normalizeError } from './errors'

const PUBLIC_PATHS = [
  '/auth/login',
  '/auth/refresh-token',
  '/auth/forgot-password',
  '/auth/reset-password',
]

const MUTATING_METHODS = new Set(['post', 'put', 'patch', 'delete'])

const isPublic = (url?: string) => {
  if (!url) return false
  const clean = url.startsWith('/') ? url : `/${url}`
  return PUBLIC_PATHS.some((p) => clean.startsWith(p))
}

export const sessionHooks: { onSessionExpired: () => void } = {
  onSessionExpired: () => {},
}

interface RetriableRequestConfig extends InternalAxiosRequestConfig {
  _retried?: boolean
}

let refreshingPromise: Promise<string> | null = null

/**
 * Single-flight token refresh: Concurrent 401 requests all wait for the exact same promise.
 */
export function refreshAccessToken(): Promise<string> {
  if (!refreshingPromise) {
    refreshingPromise = doRefresh().finally(() => {
      refreshingPromise = null
    })
  }
  return refreshingPromise
}

async function doRefresh(): Promise<string> {
  const session = tokens.readSession()
  if (!session?.refreshToken) {
    throw new ApiError({
      message: 'No administrative session found to refresh.',
      status: 401,
      kind: 'unauthorized',
    })
  }

  try {
    // Direct axios call without interceptor to avoid recursion
    const res = await axios.post<{ accessToken?: string }>(
      `${config.apiBaseUrl}/api/v1/admin/auth/refresh-token`,
      { refreshToken: session.refreshToken }
    )
    const nextToken = res.data?.accessToken
    if (!nextToken) {
      throw new ApiError({
        message: 'Platform refresh returned an empty access token.',
        status: 401,
        kind: 'unauthorized',
      })
    }
    tokens.setAccess(nextToken)
    return nextToken
  } catch (error) {
    throw normalizeError(error)
  }
}

export function createAdminApiClient(): AxiosInstance {
  const client = axios.create({
    baseURL: `${config.apiBaseUrl}/api/v1/admin`,
    timeout: 30_000,
  })

  // 1. Request Interceptor
  client.interceptors.request.use((cfg) => {
    // Inject Authorization Header
    if (!isPublic(cfg.url)) {
      const token = tokens.getAccess()
      if (token) {
        cfg.headers.set('Authorization', `Bearer ${token}`)
      }
    }

    // Mutating Idempotency: Generate only if not already set.
    // Retried requests will preserve and reuse their original idempotency key.
    const method = (cfg.method ?? 'get').toLowerCase()
    if (MUTATING_METHODS.has(method) && !cfg.headers.has('X-Idempotency-Key')) {
      cfg.headers.set('X-Idempotency-Key', crypto.randomUUID())
    }

    return cfg
  })

  // 2. Response Interceptor (Single-flight 401 retry)
  client.interceptors.response.use(
    (res) => res,
    async (error: AxiosError) => {
      const cfg = error.config as RetriableRequestConfig | undefined

      if (error.response?.status === 401 && cfg && !cfg._retried && !isPublic(cfg.url)) {
        cfg._retried = true
        try {
          const freshToken = await refreshAccessToken()
          // Update the auth header with the new token while preserving original idempotency key and body
          cfg.headers.set('Authorization', `Bearer ${freshToken}`)
          return await client.request(cfg)
        } catch (retryError) {
          const normalized = normalizeError(retryError)
          if (normalized.kind === 'unauthorized' || normalized.kind === 'forbidden') {
            tokens.clearSession()
            sessionHooks.onSessionExpired()
          }
          throw normalized
        }
      }

      if (error.response?.status === 401 && !isPublic(cfg?.url)) {
        tokens.clearSession()
        sessionHooks.onSessionExpired()
      }

      throw normalizeError(error)
    }
  )

  return client
}

export const adminApi = createAdminApiClient()

