import { beforeEach, describe, expect, it, vi } from 'vitest'

// The settings are cached per school inside the module, so each test loads a fresh copy.
async function load(configResult: () => Promise<unknown>) {
  vi.resetModules()
  vi.doMock('@/lib/config', () => ({ config: { recaptchaSiteKey: '' } }))
  vi.doMock('@/lib/api/mutator', () => ({ apiRequest: configResult }))
  return import('./recaptcha')
}

beforeEach(() => { delete (window as { grecaptcha?: unknown }).grecaptcha })

describe('getRecaptchaToken', () => {
  it('asks for nothing when the backend has the check switched off', async () => {
    const r = await load(async () => ({ recaptchaEnabled: false, recaptchaSiteKey: 'k' }))
    expect(await r.getRecaptchaToken('login')).toBeUndefined()
  })

  it('makes a token for the named action with the key the backend published', async () => {
    const execute = vi.fn(async () => 'TOKEN-1')
    ;(window as unknown as { grecaptcha: unknown }).grecaptcha = { ready: (cb: () => void) => cb(), execute }
    const r = await load(async () => ({ recaptchaEnabled: true, recaptchaSiteKey: 'site-key' }))
    expect(await r.getRecaptchaToken('login')).toBe('TOKEN-1')
    expect(execute).toHaveBeenCalledWith('site-key', { action: 'login' })
  })

  it('treats a missing key as the check being off, even if enabled is true', async () => {
    const r = await load(async () => ({ recaptchaEnabled: true, recaptchaSiteKey: '' }))
    expect(await r.getRecaptchaToken('login')).toBeUndefined()
  })

  it('does not block sign-in when the config cannot be fetched and no build key is set', async () => {
    const r = await load(async () => { throw new Error('offline') })
    expect(await r.getRecaptchaToken('login')).toBeUndefined()
  })
})

describe('helpers', () => {
  it('recognises the backend failure and nothing else', async () => {
    const r = await load(async () => ({}))
    expect(r.isCaptchaFailure({ status: 400, message: 'reCAPTCHA verification failed' })).toBe(true)
    expect(r.isCaptchaFailure({ status: 400, message: 'Invalid email or password' })).toBe(false)
    expect(r.isCaptchaFailure({ status: 401, message: 'captcha' })).toBe(false)
  })
  it('only fills in a placeholder when there is no real token', async () => {
    const r = await load(async () => ({}))
    expect(r.tokenOrPlaceholder('real')).toBe('real')
    expect(r.tokenOrPlaceholder(undefined)).toBe('recaptcha-not-required')
  })
})
