import axios from 'axios'

export type ApiErrorKind =
  | 'validation'
  | 'unauthorized'
  | 'forbidden'
  | 'not_found'
  | 'conflict'
  | 'server'
  | 'rate_limited'
  | 'network'
  | 'cancelled'
  | 'unknown'

/** The one error type the UI ever sees. */
export class ApiError extends Error {
  readonly status: number | null
  readonly kind: ApiErrorKind
  readonly fieldErrors: Record<string, string>
  /** Machine-readable code from the backend, when it sent one. */
  readonly code: string | null
  /** Seconds the server asked us to wait, when it sent a Retry-After header. */
  readonly retryAfter: number | null

  constructor(init: { message: string; status?: number | null; kind: ApiErrorKind; fieldErrors?: Record<string, string>; code?: string | null; retryAfter?: number | null }) {
    super(init.message)
    this.name = 'ApiError'
    this.status = init.status ?? null
    this.kind = init.kind
    this.fieldErrors = init.fieldErrors ?? {}
    this.code = init.code ?? null
    this.retryAfter = init.retryAfter ?? null
  }
}

const FRIENDLY: Record<ApiErrorKind, string> = {
  validation: 'Some of the information is missing or not valid. Check the highlighted fields.',
  unauthorized: 'Your session has ended. Please sign in again.',
  forbidden: "You don't have permission to do this in the current branch.",
  not_found: "We couldn't find what you were looking for.",
  conflict: 'This conflicts with existing data. Refresh and try again.',
  server: 'Something went wrong on our side. Please try again in a moment.',
  rate_limited: 'Too many requests. Please wait a moment and try again.',
  network: "We couldn't reach the server. Check your connection and try again.",
  cancelled: 'The request was cancelled.',
  unknown: 'Something unexpected happened.',
}

/** Backend subscription error codes get their own explanation, independent of RBAC 403s. */
const SUBSCRIPTION_CODE_MESSAGES: Record<string, string> = {
  SUBSCRIPTION_INACTIVE: 'Your school does not have an active subscription. Renew or upgrade to continue using this feature.',
  FEATURE_NOT_ENTITLED: 'Your current subscription does not include this feature. View your plan to see what is available.',
  PLAN_LIMIT_REACHED: 'Your plan has reached its limit for this resource. View your plan to check your usage.',
}

function kindFromStatus(status: number | null): ApiErrorKind {
  if (status === null) return 'network'
  if (status === 400 || status === 422) return 'validation'
  if (status === 401) return 'unauthorized'
  if (status === 403) return 'forbidden'
  if (status === 404) return 'not_found'
  if (status === 409) return 'conflict'
  if (status === 429) return 'rate_limited'
  if (status >= 500) return 'server'
  return 'unknown'
}

/** Retry-After is either a number of seconds or an HTTP date. */
function readRetryAfter(headers: unknown): number | null {
  if (!headers || typeof headers !== 'object') return null
  const raw = (headers as Record<string, unknown>)['retry-after'] ?? (headers as Record<string, unknown>)['Retry-After']
  if (raw === undefined || raw === null || raw === '') return null
  const seconds = Number(raw)
  if (Number.isFinite(seconds) && seconds >= 0) return Math.ceil(seconds)
  const when = Date.parse(String(raw))
  if (!Number.isNaN(when)) return Math.max(0, Math.ceil((when - Date.now()) / 1000))
  return null
}

// The contract declares no error body, so read the common shapes defensively.
function readBody(data: unknown): { message?: string; fieldErrors: Record<string, string>; code?: string } {
  const fieldErrors: Record<string, string> = {}
  if (typeof data === 'string') return { message: data.trim().length < 200 ? data.trim() || undefined : undefined, fieldErrors }
  if (!data || typeof data !== 'object') return { fieldErrors }
  const body = data as Record<string, unknown>
  const code = typeof body.code === 'string' && body.code ? body.code : undefined
  const raw = body.errors ?? body.fieldErrors ?? body.violations
  if (Array.isArray(raw)) {
    for (const item of raw) {
      if (item && typeof item === 'object') {
        const it = item as Record<string, unknown>
        const field = String(it.field ?? it.name ?? it.path ?? '')
        const msg = String(it.message ?? it.defaultMessage ?? it.error ?? '')
        if (field && msg) fieldErrors[field] = msg
      }
    }
  } else if (raw && typeof raw === 'object') {
    for (const [k, v] of Object.entries(raw as Record<string, unknown>)) {
      fieldErrors[k] = Array.isArray(v) ? String(v[0]) : String(v)
    }
  }
  // Backend shape: { timestamp, status, error, message }. `error` is just the HTTP reason phrase, so it is ignored.
  const candidate = body.message ?? body.detail ?? body.title
  return { message: typeof candidate === 'string' && candidate ? candidate : undefined, fieldErrors, code }
}

export function normalizeError(err: unknown): ApiError {
  if (err instanceof ApiError) return err
  if (axios.isCancel(err)) return new ApiError({ message: FRIENDLY.cancelled, kind: 'cancelled' })
  if (axios.isAxiosError(err)) {
    const status = err.response?.status ?? null
    const kind = kindFromStatus(status)
    const { message, fieldErrors, code } = readBody(err.response?.data)
    const retryAfter = kind === 'rate_limited' ? readRetryAfter(err.response?.headers) : null
    if (code && SUBSCRIPTION_CODE_MESSAGES[code]) {
      return new ApiError({ message: SUBSCRIPTION_CODE_MESSAGES[code], status, kind, fieldErrors, code })
    }
    if (kind === 'rate_limited') {
      const text = retryAfter === null
        ? FRIENDLY.rate_limited
        : `Too many requests. Please wait ${retryAfter} second${retryAfter === 1 ? '' : 's'} and try again.`
      return new ApiError({ message: text, status, kind, fieldErrors, code, retryAfter })
    }
    // Server text is shown for 4xx (it is meant for people); 5xx and network use friendly copy.
    const useServerText = message && status !== null && status < 500 && kind !== 'unauthorized' && kind !== 'forbidden'
    return new ApiError({ message: useServerText ? message : FRIENDLY[kind], status, kind, fieldErrors, code })
  }
  // Preserve original error message for non-axios errors (e.g., JavaScript errors during PDF generation)
  const originalMessage = err instanceof Error ? err.message : String(err)
  return new ApiError({ message: originalMessage || FRIENDLY.unknown, kind: 'unknown' })
}
