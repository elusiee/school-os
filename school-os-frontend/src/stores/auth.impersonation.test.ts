import { beforeEach, describe, expect, it } from 'vitest'
import { useAuth } from './auth'
import { tokens } from '@/lib/auth/tokens'

const profile = { id: 'u1', email: 'a@b.co', firstName: 'A', lastName: 'B' }

describe('auth.endImpersonation', () => {
  beforeEach(() => {
    tokens.clearAccess()
    sessionStorage.clear()
    localStorage.clear()
    useAuth.setState({
      status: 'anonymous',
      tenantSlug: null,
      user: null,
      organizationId: null,
      assignments: [],
      error: null,
      twoFactor: null,
    })
  })

  it('removes impersonation and clears access but keeps normal session intact', () => {
    const slug = 'school-a'
    // Set up: normal session in localStorage, impersonation in sessionStorage
    tokens.saveSession(slug, { refreshToken: 'r1', profile })
    tokens.setImpersonation(slug, { token: 'imp-token', slug, profile, exp: Math.floor(Date.now() / 1000) + 600 })
    tokens.setAccess('imp-token', slug)
    useAuth.setState({ status: 'authenticated', tenantSlug: slug, user: profile, organizationId: 'org1', assignments: [] })

    useAuth.getState().endImpersonation()

    expect(tokens.getImpersonation(slug)).toBeNull()
    expect(sessionStorage.getItem(`aula:${slug}:impersonation`)).toBeNull()
    // Normal session must remain
    expect(localStorage.getItem(`aula:${slug}:session`)).toBeTruthy()
    expect(tokens.readSession(slug)?.refreshToken).toBe('r1')
    expect(tokens.getAccess(slug)).toBeFalsy()
    expect(useAuth.getState().status).toBe('anonymous')
  })
})
