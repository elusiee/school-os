import { beforeEach, describe, expect, it, vi } from 'vitest'
import { slugFromSessionKey, handleSessionStorageEvent } from './session-sync'
import { useAuth } from '@/stores/auth'
import { tokens } from '@/lib/auth/tokens'

describe('slugFromSessionKey', () => {
  it('extracts slug from normal session key', () => {
    expect(slugFromSessionKey('aula:school-a:session')).toBe('school-a')
  })
  it('ignores other keys', () => {
    expect(slugFromSessionKey('aula:school-a:impersonation')).toBeNull()
    expect(slugFromSessionKey(null)).toBeNull()
    expect(slugFromSessionKey('other')).toBeNull()
  })
})

describe('handleSessionStorageEvent', () => {
  beforeEach(() => {
    tokens.clearAccess()
    sessionStorage.clear()
    localStorage.clear()
    useAuth.setState({ status: 'anonymous', tenantSlug: null, user: null, organizationId: null, assignments: [], error: null, twoFactor: null })
    vi.restoreAllMocks()
  })

  it('ignores events for other tenants', () => {
    useAuth.setState({ status: 'authenticated', tenantSlug: 'school-a' })
    const spy = vi.spyOn(useAuth.getState(), 'expireNormalSessionOnly')
    handleSessionStorageEvent({ key: 'aula:school-b:session', newValue: null })
    expect(spy).not.toHaveBeenCalled()
  })

  it('does nothing when impersonation is active for the slug', () => {
    useAuth.setState({ status: 'authenticated', tenantSlug: 'school-a' })
    tokens.setImpersonation('school-a', { token: 'imp-token', slug: 'school-a', profile: { id: 'u', email: 'e', firstName: 'f', lastName: 'l' } })
    const spyExpire = vi.spyOn(useAuth.getState(), 'expireNormalSessionOnly')
    handleSessionStorageEvent({ key: 'aula:school-a:session', newValue: null })
    expect(spyExpire).not.toHaveBeenCalled()
  })

  it('calls expireNormalSessionOnly when normal session removed for current tenant and not impersonating', () => {
    useAuth.setState({ status: 'authenticated', tenantSlug: 'school-a' })
    const spy = vi.spyOn(useAuth.getState(), 'expireNormalSessionOnly')
    handleSessionStorageEvent({ key: 'aula:school-a:session', newValue: null })
    expect(spy).toHaveBeenCalledTimes(1)
  })
})
