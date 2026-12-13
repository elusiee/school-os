import { beforeEach, describe, expect, it } from 'vitest'
import { tokens } from './tokens'

const profile = { id: 'u1', email: 'a@b.co', firstName: 'A', lastName: 'B' }
beforeEach(() => { tokens.clearAccess(); sessionStorage.clear(); localStorage.clear() })

describe('tokens', () => {
  it('keeps the access token in memory only', () => {
    tokens.setAccess('secret-access', 'school-a')
    expect(JSON.stringify({ ...sessionStorage })).not.toContain('secret-access')
    expect(JSON.stringify({ ...localStorage })).not.toContain('secret-access')
  })
  it('remembers which school an access token belongs to', () => {
    tokens.setAccess('t', 'school-a')
    expect(tokens.accessBelongsTo('school-a')).toBe(true)
    expect(tokens.accessBelongsTo('school-b')).toBe(false)
  })
  it('stores the normal session in localStorage per school (not sessionStorage)', () => {
    tokens.saveSession('school-a', { refreshToken: 'r1', profile })
    expect(tokens.readSession('school-a')?.refreshToken).toBe('r1')
    expect(tokens.readSession('school-b')).toBeNull()
    expect(sessionStorage.getItem('aula:school-a:session')).toBeNull()
    expect(localStorage.getItem('aula:school-a:session')).toBeTruthy()
  })
  it('clears one school without touching another', () => {
    tokens.saveSession('a', { refreshToken: 'r1', profile })
    tokens.saveSession('b', { refreshToken: 'r2', profile })
    tokens.clearSession('a')
    expect(tokens.readSession('a')).toBeNull()
    expect(tokens.readSession('b')?.refreshToken).toBe('r2')
  })
  it('ignores corrupted storage in localStorage', () => {
    localStorage.setItem('aula:a:session', '{not json')
    expect(tokens.readSession('a')).toBeNull()
  })
})
