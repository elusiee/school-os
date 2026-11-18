import axios from 'axios'

export type ApiErrorKind =
  | 'validation'
  | 'unauthorized'
  | 'forbidden'
  | 'not_found'
  | 'conflict'
  | 'server'
  | 'network'
  | 'rate_limited'
  | 'cancelled'
  | 'unknown'

/** The normalized error structure presented to the admin UI. */
export class ApiError extends Error {
  readonly status: number | null
  readonly kind: ApiErrorKind
  readonly fieldErrors: Record<string, string>

  constructor(init: {
    message: string
    status?: number | null
    kind: ApiErrorKind
    fieldErrors?: Record<string, string>
  }) {
    super(init.message)
    this.name = 'ApiError'
    this.status = init.status ?? null
    this.kind = init.kind
    this.fieldErrors = init.fieldErrors ?? {}
  }
}

const FRIENDLY: Record<ApiErrorKind, string> = {
  validation: 'Some of the submitted information is missing or not valid. Check the highlighted fields.',
  unauthorized: 'Your platform administrator session has expired. Please sign in again.',
  forbidden: 'You do not have administrative permission to perform this action.',
  not_found: 'The requested resource could not be found.',
  conflict: 'This operation conflicts with existing platform data. Refresh and try again.',
  server: 'An internal server error occurred. Please try again in a moment.',
  network: 'Could not connect to the platform server. Check your connection.',
  rate_limited: 'Too many requests. Please wait a moment and try again.',
  cancelled: 'The request was cancelled.',
  unknown: 'An unexpected error occurred.',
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

function readBody(data: unknown): { message?: string; fieldErrors: Record<string, string> } {
  const fieldErrors: Record<string, string> = {}
  if (typeof data === 'string') {
    return { message: data.trim().length < 200 ? data.trim() || undefined : undefined, fieldErrors }
  }
  if (!data || typeof data !== 'object') return { fieldErrors }

  const body = data as Record<string, unknown>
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

  // Backend shape: { timestamp, status, error, message }
  const candidate = body.message ?? body.detail ?? body.title
  return { message: typeof candidate === 'string' && candidate ? candidate : undefined, fieldErrors }
}

export function normalizeError(err: unknown): ApiError {
  if (err instanceof ApiError) return err
  if (axios.isCancel(err)) return new ApiError({ message: FRIENDLY.cancelled, kind: 'cancelled' })
  if (axios.isAxiosError(err)) {
    const status = err.response?.status ?? null
    const kind = kindFromStatus(status)
    const { message, fieldErrors } = readBody(err.response?.data)
    const useServerText = message && status !== null && status < 500 && kind !== 'unauthorized' && kind !== 'forbidden'
    return new ApiError({ message: useServerText ? message : FRIENDLY[kind], status, kind, fieldErrors })
  }
  return new ApiError({ message: FRIENDLY.unknown, kind: 'unknown' })
}

