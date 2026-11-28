import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { describe, expect, it } from 'vitest'
import { ApiError, normalizeError } from './errors'

const failed = (status: number, data: unknown = {}) => {
  const cfg = {} as InternalAxiosRequestConfig
  return new AxiosError('request failed', undefined, cfg, null, {
    data,
    status,
    statusText: '',
    headers: {},
    config: cfg,
  })
}

describe('normalizeError', () => {
  it('preserves an already normalized ApiError', () => {
    const original = new ApiError({ message: 'Custom', status: 409, kind: 'conflict' })
    expect(normalizeError(original)).toBe(original)
  })

  it('uses a short 4xx server message instead of the friendly fallback', () => {
    const error = normalizeError(failed(400, { message: 'Plan id is required' }))
    expect(error).toMatchObject({ kind: 'validation', status: 400, message: 'Plan id is required' })
  })

  it('maps a 401 to the session-expired message and hides backend details', () => {
    const error = normalizeError(failed(401, { message: 'secret token detail' }))
    expect(error.kind).toBe('unauthorized')
    expect(error.message).toMatch(/session has expired/i)
    expect(error.message).not.toContain('secret token detail')
  })

  it('maps a 403 to the permission message and hides backend details', () => {
    const error = normalizeError(failed(403, { message: 'secret rule detail' }))
    expect(error.kind).toBe('forbidden')
    expect(error.message).toMatch(/do not have administrative permission/i)
  })

  it('uses the friendly server message for a 500 even when the body has text', () => {
    const error = normalizeError(failed(500, { message: 'NullPointerException at line 42' }))
    expect(error.kind).toBe('server')
    expect(error.message).toMatch(/internal server error/i)
  })

  it('maps a missing response to a network error', () => {
    const error = normalizeError(new AxiosError('Network Error'))
    expect(error).toMatchObject({ kind: 'network', status: null })
    expect(error.message).toMatch(/could not connect/i)
  })

  it('collects field errors from backend violations', () => {
    const error = normalizeError(
      failed(422, {
        message: 'Validation failed',
        violations: [
          { field: 'organizationId', message: 'must be a uuid' },
          { field: 'durationMonths', message: 'must be positive' },
        ],
      }),
    )
    expect(error.kind).toBe('validation')
    expect(error.message).toBe('Validation failed')
    expect(error.fieldErrors).toEqual({
      organizationId: 'must be a uuid',
      durationMonths: 'must be positive',
    })
  })

  it('falls back to the unknown message for a plain error', () => {
    const error = normalizeError(new Error('boom'))
    expect(error).toMatchObject({ kind: 'unknown', message: 'An unexpected error occurred.' })
  })
})
