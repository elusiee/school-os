import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api, sessionHooks } from './client'
import { ApiError } from './errors'
import { tokens } from '@/lib/auth/tokens'
import { scope } from '@/lib/tenant/scope'

const profile = { id: 'u1', email: 'a@b.co', firstName: 'A', lastName: 'B' }
let calls: InternalAxiosRequestConfig[] = []

function respond(handler: (cfg: InternalAxiosRequestConfig, n: number) => { status: number; data?: unknown }) {
  api.defaults.adapter = async (cfg) => {
    calls.push(cfg)
    const r = handler(cfg, calls.length)
    const res = { data: r.data ?? {}, status: r.status, statusText: '', headers: {}, config: cfg }
    if (r.status >= 400) throw new AxiosError('failed', undefined, cfg, null, res)
    return res
  }
}
const header = (cfg: InternalAxiosRequestConfig, name: string) => cfg.headers.get(name) as string | undefined

beforeEach(() => {
  calls = []
  sessionStorage.clear()
  scope.setSlug('greenfield-academy')
  scope.setBranchId('branch-1')
  tokens.setAccess('old-token', 'greenfield-academy')
  tokens.saveSession('greenfield-academy', { refreshToken: 'refresh-1', profile })
  sessionHooks.onSessionExpired = vi.fn()
  vi.restoreAllMocks()
})

describe('request headers', () => {
  it('prefixes the school slug and adds token and active branch', async () => {
    respond(() => ({ status: 200 }))
    await api.get('/students')
    expect(calls[0].baseURL).toMatch(/\/greenfield-academy\/api\/v1$/)
    expect(header(calls[0], 'Authorization')).toBe('Bearer old-token')
    expect(header(calls[0], 'X-Active-Branch')).toBe('branch-1')
  })
  it('sends no token or branch on public auth endpoints', async () => {
    respond(() => ({ status: 200 }))
    await api.post('/auth/login', { email: 'a', password: 'b' })
    expect(header(calls[0], 'Authorization')).toBeUndefined()
    expect(header(calls[0], 'X-Active-Branch')).toBeUndefined()
  })
  it('sends no token or branch on the second 2FA login step', async () => {
    respond(() => ({ status: 200 }))
    await api.post('/auth/2fa/login', { challengeToken: 'ch', code: '123456' })
    expect(header(calls[0], 'Authorization')).toBeUndefined()
    expect(header(calls[0], 'X-Active-Branch')).toBeUndefined()
  })
  it('adds an idempotency key to writes only', async () => {
    respond(() => ({ status: 200 }))
    await api.post('/students', {})
    await api.get('/students')
    expect(header(calls[0], 'X-Idempotency-Key')).toBeTruthy()
    expect(header(calls[1], 'X-Idempotency-Key')).toBeUndefined()
  })
  it('follows the active branch when it changes', async () => {
    respond(() => ({ status: 200 }))
    scope.setBranchId('branch-2')
    await api.get('/students')
    expect(header(calls[0], 'X-Active-Branch')).toBe('branch-2')
  })
  it('never sends one school\'s token to another school', async () => {
    respond(() => ({ status: 200 }))
    scope.setSlug('riverside-college')
    await api.get('/students')
    expect(header(calls[0], 'Authorization')).toBeUndefined()
    expect(calls[0].baseURL).toMatch(/riverside-college/)
  })
  it('refuses to send a request with no school selected', async () => {
    scope.setSlug(null)
    respond(() => ({ status: 200 }))
    await expect(api.get('/students')).rejects.toBeInstanceOf(ApiError)
    expect(calls).toHaveLength(0)
  })
})

describe('school registration', () => {
  it('has no school in its path and sends no credentials', async () => {
    scope.setSlug(null)
    respond(() => ({ status: 200 }))
    await api.post('/auth/register', {})
    expect(calls[0].baseURL).toMatch(/\/api\/v1$/)
    expect(calls[0].baseURL).not.toContain('undefined')
    expect(header(calls[0], 'Authorization')).toBeUndefined()
  })
})

describe('401 refresh', () => {
  it('refreshes once, then retries the request with the new token', async () => {
    const post = vi.spyOn(axios, 'post').mockResolvedValue({ data: { accessToken: 'new-token' } })
    respond((cfg) => ({ status: header(cfg, 'Authorization') === 'Bearer new-token' ? 200 : 401, data: { ok: true } }))
    const res = await api.get('/students')
    expect(res.status).toBe(200)
    expect(post).toHaveBeenCalledTimes(1)
    expect(post.mock.calls[0][1]).toEqual({ refreshToken: 'refresh-1' })
    expect(calls).toHaveLength(2)
    expect(tokens.getAccess()).toBe('new-token')
  })
  it('shares one refresh between parallel 401s', async () => {
    const post = vi.spyOn(axios, 'post').mockImplementation(() => new Promise((r) => setTimeout(() => r({ data: { accessToken: 'new-token' } }), 10)))
    respond((cfg) => ({ status: header(cfg, 'Authorization') === 'Bearer new-token' ? 200 : 401 }))
    await Promise.all([api.get('/a'), api.get('/b'), api.get('/c')])
    expect(post).toHaveBeenCalledTimes(1)
  })
  it('signs the user out when the refresh is rejected', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(new AxiosError('no', undefined, undefined, null, { status: 401, data: {}, statusText: '', headers: {}, config: {} as InternalAxiosRequestConfig }))
    respond(() => ({ status: 401 }))
    await expect(api.get('/students')).rejects.toMatchObject({ kind: 'unauthorized' })
    expect(sessionHooks.onSessionExpired).toHaveBeenCalledTimes(1)
  })
  it('does not sign out when the network is down during refresh', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(new AxiosError('Network Error'))
    respond(() => ({ status: 401 }))
    await expect(api.get('/students')).rejects.toMatchObject({ kind: 'network' })
    expect(sessionHooks.onSessionExpired).not.toHaveBeenCalled()
  })
  it('cannot loop: a second 401 after a successful refresh ends the session', async () => {
    const post = vi.spyOn(axios, 'post').mockResolvedValue({ data: { accessToken: 'new-token' } })
    respond(() => ({ status: 401 }))
    await expect(api.get('/students')).rejects.toMatchObject({ kind: 'unauthorized' })
    expect(post).toHaveBeenCalledTimes(1)
    expect(calls).toHaveLength(2)
    expect(sessionHooks.onSessionExpired).toHaveBeenCalled()
  })
})

describe('two-factor checks on a signed-in session', () => {
  it('treats a wrong code as an ordinary error, without refreshing or ending the session', async () => {
    const post = vi.spyOn(axios, 'post')
    respond(() => ({ status: 401 }))
    await expect(api.post('/auth/2fa/disable', { password: 'p', code: '000000' })).rejects.toMatchObject({ kind: 'unauthorized' })
    expect(post).not.toHaveBeenCalled()
    expect(calls).toHaveLength(1)
    expect(sessionHooks.onSessionExpired).not.toHaveBeenCalled()
  })
})

describe('error handling', () => {
  it('turns 403 into a forbidden error without refreshing or signing out', async () => {
    const post = vi.spyOn(axios, 'post')
    respond(() => ({ status: 403, data: { message: 'internal detail' } }))
    const err = await api.get('/audit/logs').catch((e) => e)
    expect(err).toBeInstanceOf(ApiError)
    expect(err.kind).toBe('forbidden')
    expect(err.message).not.toContain('internal detail')
    expect(post).not.toHaveBeenCalled()
    expect(sessionHooks.onSessionExpired).not.toHaveBeenCalled()
  })
  it.each([[400, 'validation'], [404, 'not_found'], [409, 'conflict'], [500, 'server']])('maps %i to %s', async (status, kind) => {
    respond(() => ({ status }))
    await expect(api.get('/x')).rejects.toMatchObject({ kind, status })
  })
  it('reads the backend error body { timestamp, status, error, message }', async () => {
    respond(() => ({ status: 409, data: { timestamp: '2026-10-06T00:00:00Z', status: 409, error: 'Conflict', message: 'Admission number already exists' } }))
    const err = await api.post('/students', {}).catch((e) => e)
    expect(err.message).toBe('Admission number already exists')
    expect(err.status).toBe(409)
  })
  it('never shows the reason phrase or server detail for 5xx', async () => {
    respond(() => ({ status: 500, data: { status: 500, error: 'Internal Server Error', message: 'NullPointerException at X.java:42' } }))
    const err = await api.get('/x').catch((e) => e)
    expect(err.message).not.toContain('NullPointer')
    expect(err.message).not.toBe('Internal Server Error')
  })
  it('reads field errors from common body shapes', async () => {
    respond(() => ({ status: 400, data: { message: 'Invalid', errors: [{ field: 'email', message: 'Already used' }] } }))
    const err = await api.post('/users', {}).catch((e) => e)
    expect(err.fieldErrors).toEqual({ email: 'Already used' })
    expect(err.message).toBe('Already used')
  })
})
