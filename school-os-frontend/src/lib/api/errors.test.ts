import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { describe, expect, it } from 'vitest'
import { normalizeError } from './errors'

const failed = (status: number, headers: Record<string, string> = {}, data: unknown = {}) => {
  const cfg = {} as InternalAxiosRequestConfig
  return new AxiosError('x', undefined, cfg, null, { data, status, statusText: '', headers, config: cfg })
}

describe('rate limiting', () => {
  it('says how long to wait when the server does', () => {
    const e = normalizeError(failed(429, { 'retry-after': '12' }))
    expect(e.kind).toBe('rate_limited')
    expect(e.retryAfter).toBe(12)
    expect(e.message).toBe('Too many requests. Please wait 12 seconds and try again.')
  })
  it('still helps when there is no Retry-After', () => {
    const e = normalizeError(failed(429))
    expect(e.kind).toBe('rate_limited')
    expect(e.retryAfter).toBeNull()
    expect(e.message).toMatch(/wait a moment/)
  })
})
