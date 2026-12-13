import { describe, expect, it } from 'vitest'
import { resolveRoleId } from './workspace'

describe('resolveRoleId', () => {
  const base = {
    status: 'authenticated',
    slug: 'school-a',
    userId: 'user-1',
  }

  it('selects the only assignment when exactly one PARENT assignment is available', () => {
    const roles = [{ id: 'assign-parent-1', roleName: 'PARENT', scopeLabel: 'All campuses' }]
    expect(resolveRoleId({ ...base, roles, storedRole: null, rememberedRole: null })).toBe('assign-parent-1')
  })

  it('selects the only assignment when exactly one non-parent assignment is available', () => {
    const roles = [{ id: 'assign-teacher-1', roleName: 'TEACHER', scopeLabel: 'Branch A' }]
    expect(resolveRoleId({ ...base, roles, storedRole: null, rememberedRole: null })).toBe('assign-teacher-1')
  })

  it('prefers a valid stored selection over remembered and auto-select', () => {
    const roles = [
      { id: 'assign-a', roleName: 'PARENT', scopeLabel: 'All campuses' },
      { id: 'assign-b', roleName: 'TEACHER', scopeLabel: 'Branch A' },
    ]
    expect(resolveRoleId({ ...base, roles, storedRole: 'assign-b', rememberedRole: 'assign-a' })).toBe('assign-b')
  })

  it('uses remembered selection when no valid stored selection exists', () => {
    const roles = [
      { id: 'assign-a', roleName: 'PARENT', scopeLabel: 'All campuses' },
      { id: 'assign-b', roleName: 'TEACHER', scopeLabel: 'Branch A' },
    ]
    expect(resolveRoleId({ ...base, roles, storedRole: 'not-in-list', rememberedRole: 'assign-a' })).toBe('assign-a')
  })

  it('keeps null when multiple assignments exist with no valid stored/remembered selection', () => {
    const roles = [
      { id: 'assign-a', roleName: 'PARENT', scopeLabel: 'All campuses' },
      { id: 'assign-b', roleName: 'TEACHER', scopeLabel: 'Branch A' },
    ]
    expect(resolveRoleId({ ...base, roles, storedRole: null, rememberedRole: null })).toBeNull()
  })

  it('falls back to the only assignment when stored and remembered are invalid', () => {
    const roles = [{ id: 'assign-only', roleName: 'PARENT', scopeLabel: 'All campuses' }]
    expect(resolveRoleId({ ...base, roles, storedRole: 'bad', rememberedRole: 'also-bad' })).toBe('assign-only')
  })

  it('returns null when there are zero assignments', () => {
    expect(resolveRoleId({ ...base, roles: [], storedRole: null, rememberedRole: null })).toBeNull()
  })

  it('returns null when not authenticated', () => {
    const roles = [{ id: 'assign-only', roleName: 'PARENT', scopeLabel: 'All campuses' }]
    expect(resolveRoleId({ ...base, status: 'anonymous', roles, storedRole: null, rememberedRole: null })).toBeNull()
  })
})
