import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { describe, expect, it } from 'vitest'
import { normalizeError } from './errors'

const failed = (status: number, headers: Record<string, string> = {}, data: unknown = {}) => {
  const cfg = {} as InternalAxiosRequestConfig
  return new AxiosError('x', undefined, cfg, null, { data, status, statusText: '', headers, config: cfg })
}

describe('machine-readable error codes', () => {
  it('keeps a code from a 4xx body even when the message is hidden', () => {
    const e = normalizeError(failed(403, {}, { status: 403, error: 'Forbidden', code: 'EMAIL_NOT_VERIFIED' }))
    expect(e.kind).toBe('forbidden')
    expect(e.code).toBe('EMAIL_NOT_VERIFIED')
  })
})

describe('subscription restrictions', () => {
  it('explains an inactive subscription instead of hiding it behind RBAC copy', () => {
    const e = normalizeError(failed(403, {}, { status: 403, error: 'Forbidden', code: 'SUBSCRIPTION_INACTIVE' }))
    expect(e.kind).toBe('forbidden')
    expect(e.code).toBe('SUBSCRIPTION_INACTIVE')
    expect(e.message).toMatch(/active subscription/i)
    expect(e.message).not.toMatch(/don't have permission/i)
  })
  it('explains a feature that the plan does not include', () => {
    const e = normalizeError(failed(403, {}, { status: 403, error: 'Forbidden', code: 'FEATURE_NOT_ENTITLED', resource: 'reports' }))
    expect(e.code).toBe('FEATURE_NOT_ENTITLED')
    expect(e.message).toMatch(/current subscription does not include this feature/i)
  })
  it('explains a reached plan limit', () => {
    const e = normalizeError(failed(409, {}, { status: 409, error: 'Conflict', code: 'PLAN_LIMIT_REACHED' }))
    expect(e.kind).toBe('conflict')
    expect(e.code).toBe('PLAN_LIMIT_REACHED')
    expect(e.message).toMatch(/reached its limit/i)
  })
  it('keeps the ordinary RBAC message for other 403s', () => {
    const e = normalizeError(failed(403, {}, { status: 403, error: 'Forbidden', message: 'secret backend detail' }))
    expect(e.message).toMatch(/don't have permission/i)
  })
})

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
