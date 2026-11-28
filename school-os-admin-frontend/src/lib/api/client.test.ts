import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { adminApi, sessionHooks } from './client'
import { tokens } from '@/lib/auth/tokens'
import { config } from '@/lib/config'

let calls: InternalAxiosRequestConfig[] = []

function respond(handler: (cfg: InternalAxiosRequestConfig, n: number) => { status: number; data?: unknown }) {
  adminApi.defaults.adapter = async (cfg) => {
    calls.push(cfg)
    const result = handler(cfg, calls.length)
    const response = {
      data: result.data ?? {},
      status: result.status,
      statusText: '',
      headers: {},
      config: cfg,
    }
    if (result.status >= 400) {
      throw new AxiosError('request failed', undefined, cfg, null, response)
    }
    return response
  }
}

const header = (cfg: InternalAxiosRequestConfig, name: string): string | undefined => {
  const value = cfg.headers.get(name)
  return value === undefined ? undefined : String(value)
}

beforeEach(() => {
  calls = []
  tokens.setAccess('admin-token')
  tokens.saveSession({
    refreshToken: 'refresh-1',
    profile: { id: 'u1', email: 'a@b.co', firstName: 'Admin', lastName: 'User' },
  })
  sessionHooks.onSessionExpired = vi.fn()
  vi.restoreAllMocks()
})

describe('adminApi request configuration', () => {
  it('targets the admin API under the configured base URL', async () => {
    respond(() => ({ status: 200 }))

    await adminApi.get('/organizations')

    expect(calls[0].baseURL).toBe(`${config.apiBaseUrl}/api/v1/admin`)
    expect(calls[0].url).toBe('/organizations')
  })

  it('attaches the administrator bearer token to protected requests', async () => {
    respond(() => ({ status: 200 }))

    await adminApi.get('/subscription-instalments', { params: { status: 'PENDING' } })

    expect(header(calls[0], 'Authorization')).toBe('Bearer admin-token')
    expect(calls[0].params).toEqual({ status: 'PENDING' })
  })

  it('omits the bearer token on public auth endpoints', async () => {
    respond(() => ({ status: 200 }))

    await adminApi.post('/auth/login', { email: 'a@b.co', password: 'secret' })

    expect(header(calls[0], 'Authorization')).toBeUndefined()
    expect(header(calls[0], 'X-Idempotency-Key')).toBeTruthy()
  })

  it('adds an idempotency key to writes but not to reads', async () => {
    respond(() => ({ status: 200 }))

    await adminApi.post('/entitlement-overrides', {})
    await adminApi.get('/payment-events')

    expect(header(calls[0], 'X-Idempotency-Key')).toBeTruthy()
    expect(header(calls[1], 'X-Idempotency-Key')).toBeUndefined()
  })
})

describe('adminApi 401 refresh', () => {
  it('refreshes once and retries with the new token', async () => {
    const post = vi.spyOn(axios, 'post').mockResolvedValue({ data: { accessToken: 'fresh-token' } })
    respond((cfg) => ({ status: header(cfg, 'Authorization') === 'Bearer fresh-token' ? 200 : 401 }))

    const response = await adminApi.get('/subscriptions')

    expect(response.status).toBe(200)
    expect(post).toHaveBeenCalledTimes(1)
    expect(calls).toHaveLength(2)
    expect(header(calls[1], 'Authorization')).toBe('Bearer fresh-token')
    expect(tokens.getAccess()).toBe('fresh-token')
  })

  it('expires the session when refresh fails with an unauthorized response', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(
      new AxiosError('no session', undefined, undefined, null, {
        status: 401,
        statusText: '',
        headers: {},
        config: {} as InternalAxiosRequestConfig,
        data: {},
      }),
    )
    respond(() => ({ status: 401 }))

    await expect(adminApi.get('/subscriptions')).rejects.toMatchObject({ kind: 'unauthorized' })
    expect(sessionHooks.onSessionExpired).toHaveBeenCalledTimes(1)
  })
})
