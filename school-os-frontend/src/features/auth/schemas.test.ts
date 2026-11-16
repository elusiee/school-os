import { describe, expect, it } from 'vitest'
import { loginSchema, registerSchema, slugify } from './schemas'

describe('loginSchema', () => {
  it('accepts valid credentials', () => expect(loginSchema.safeParse({ email: 'a@school.edu', password: 'x' }).success).toBe(true))
  it('rejects a malformed email', () => expect(loginSchema.safeParse({ email: 'nope', password: 'x' }).success).toBe(false))
  it('requires a password', () => expect(loginSchema.safeParse({ email: 'a@b.co', password: '' }).success).toBe(false))
})
describe('registerSchema (mirrors OrganizationRegistrationRequest)', () => {
  const ok = { organizationName: 'Greenfield', schoolSlug: 'greenfield-academy', email: 's@g.edu', ownerFirstName: 'A', ownerLastName: 'B', ownerEmail: 'a@g.edu', ownerPassword: 'longenough' }
  it('accepts the required fields only', () => expect(registerSchema.safeParse(ok).success).toBe(true))
  it('enforces the 8 character password minimum from the contract', () => expect(registerSchema.safeParse({ ...ok, ownerPassword: 'short' }).success).toBe(false))
  it('requires a school address in the backend slug format', () => {
    for (const bad of ['', ' ', 'has space', '-lead', 'trail-', 'double--hyphen', 'under_score']) expect(registerSchema.safeParse({ ...ok, schoolSlug: bad }).success, bad).toBe(false)
    for (const good of ['a', 'greenfield-academy', 'School2']) expect(registerSchema.safeParse({ ...ok, schoolSlug: good }).success, good).toBe(true)
  })
  it('requires the school name', () => expect(registerSchema.safeParse({ ...ok, organizationName: ' ' }).success).toBe(false))
  it('validates both email fields', () => {
    expect(registerSchema.safeParse({ ...ok, email: 'x' }).success).toBe(false)
    expect(registerSchema.safeParse({ ...ok, ownerEmail: 'x' }).success).toBe(false)
  })
})

describe('slugify', () => {
  it('turns a school name into a valid address', () => {
    expect(slugify('Greenfield Academy')).toBe('greenfield-academy')
    expect(slugify("St. Mary's College")).toBe('st-marys-college')
    expect(slugify('  École  Léon -- 2 ')).toBe('ecole-leon-2')
    expect(slugify('***')).toBe('')
  })
})
