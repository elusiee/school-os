import { describe, expect, it } from 'vitest'
import { buildChanges, isSecretKey } from './delivery-settings-model'

describe('delivery settings', () => {
  it('hides names that look like secrets', () => {
    for (const k of ['smtp.password', 'SMTP_PASS', 'apiKey', 'api_key', 'auth.token', 'clientSecret', 'private.key']) expect(isSecretKey(k)).toBe(true)
    for (const k of ['smtp.host', 'from.address', 'port', 'sender']) expect(isSecretKey(k)).toBe(false)
  })
  it('sends only what changed', () => {
    const existing = { host: 'mail.x.com', port: '25', password: '********' }
    expect(buildChanges(existing, {}, [])).toEqual({ configurations: {} })
    expect(buildChanges(existing, { host: 'mail.x.com', port: '587' }, [])).toEqual({ configurations: { port: '587' } })
    expect(buildChanges(existing, { password: '********' }, [])).toEqual({ configurations: {} })
  })
  it('sends new settings configured from scratch', () => {
    expect(buildChanges({}, { SMTP_HOST: 'smtp.gmail.com', SMTP_PORT: '587' }, [])).toEqual({
      configurations: { SMTP_HOST: 'smtp.gmail.com', SMTP_PORT: '587' },
    })
  })
  it('adds new settings, trimming the name and skipping empty rows', () => {
    const existing = { host: 'mail.x.com' }
    expect(buildChanges(existing, {}, [{ id: 1, key: ' from ', value: 'a@b.c' }, { id: 2, key: '', value: '' }])).toEqual({ configurations: { from: 'a@b.c' } })
  })
  it('refuses a nameless or repeated new setting', () => {
    const existing = { host: 'mail.x.com' }
    expect(buildChanges(existing, {}, [{ id: 1, key: '', value: 'x' }]).error).toBe('Give every new setting a name.')
    expect(buildChanges(existing, {}, [{ id: 1, key: 'host', value: 'x' }]).error).toBe('"host" is already listed.')
    expect(buildChanges(existing, {}, [{ id: 1, key: 'a', value: '1' }, { id: 2, key: 'a', value: '2' }]).error).toBe('"a" is already listed.')
  })
})
