export class ApiError extends Error {
  declare status: number | null
  declare kind: 'unauthorized' | 'forbidden' | 'not-found' | 'conflict' | 'validation' | 'server' | 'network' | 'unknown'
  declare details: Record<string, unknown> | null

  constructor(payload: {
    message?: string
    status?: number | null
    kind?: ApiError['kind']
    details?: Record<string, unknown> | null
  }) {
    super(payload.message ?? 'An error occurred')
    this.name = 'ApiError'
    this.status = payload.status ?? null
    this.kind = payload.kind ?? 'unknown'
    this.details = payload.details ?? null
  }
}

export function normalizeError(error: unknown): ApiError {
  if (error instanceof ApiError) return error

  const axiosError = error as { response?: { status?: number; data?: unknown }; message?: string; code?: string }
  const status = axiosError.response?.status ?? null

  if (!status || axiosError.code === 'ECONNABORTED' || axiosError.code === 'ERR_NETWORK') {
    return new ApiError({
      message: 'Unable to reach the website API. Please try again later.',
      kind: 'network',
    })
  }

  if (status === 404) {
    return new ApiError({ message: 'Not found.', status: 404, kind: 'not-found' })
  }
  if (status === 401) return new ApiError({ message: 'Unauthorized.', status: 401, kind: 'unauthorized' })
  if (status === 403) return new ApiError({ message: 'Forbidden.', status: 403, kind: 'forbidden' })
  if (status === 409) return new ApiError({ message: 'Conflict.', status: 409, kind: 'conflict' })
  if (status === 422) return new ApiError({ message: 'Validation failed.', status: 422, kind: 'validation', details: axiosError.response?.data as Record<string, unknown> })
  if (status && status >= 500) return new ApiError({ message: 'Server error.', status, kind: 'server' })

  return new ApiError({ message: axiosError.message ?? 'An error occurred.', status, kind: 'unknown' })
}
