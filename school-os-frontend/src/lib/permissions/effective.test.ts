import { describe, expect, it } from 'vitest'
import type { AuthorizationAssignment } from '@/lib/api/generated/model'
import { computeAccess, hasAllPermissions, hasAnyPermission, hasAnyWithPrefix, hasBroadPermission, hasPermission, hasSchoolWidePermission, visibleAssignments } from './effective'

const org = (permissions: string[]): AuthorizationAssignment => ({ assignmentId: 'o', role: { name: 'Anything' }, scope: { type: 'ORGANIZATION' }, permissions })
const branch = (id: string, permissions: string[]): AuthorizationAssignment => ({ assignmentId: id, role: { name: 'Anything' }, scope: { type: 'BRANCH', branch: { id, name: id } }, permissions })
const scoped = (permissions: string[]): AuthorizationAssignment => ({ assignmentId: 's', role: { name: 'Teacher' }, scope: { type: 'BRANCH', branch: { id: 'b1', name: 'b1' }, resources: [{ id: 'r1', type: 'CLASS_SECTION', resourceId: 'c' }] }, permissions })
// The backend never fills classInfo / classSection / subject, only the resources list. This is what it really sends.
const legacyScoped = (permissions: string[]): AuthorizationAssignment => ({ assignmentId: 'l', role: { name: 'Teacher' }, scope: { type: 'BRANCH', branch: { id: 'b1', name: 'b1' }, classSection: { id: 'c', name: 'JSS2 A' } }, permissions })

describe('computeAccess', () => {
  it('applies organization-wide permissions in every branch', () => {
    const a = computeAccess([org(['STUDENT_VIEW'])], 'b1')
    expect(hasPermission(a, 'STUDENT_VIEW')).toBe(true)
    expect(hasPermission(computeAccess([org(['STUDENT_VIEW'])], 'b2'), 'STUDENT_VIEW')).toBe(true)
  })
  it('applies branch permissions only in that branch', () => {
    const list = [branch('b1', ['PAYMENT_VIEW'])]
    expect(hasPermission(computeAccess(list, 'b1'), 'PAYMENT_VIEW')).toBe(true)
    expect(hasPermission(computeAccess(list, 'b2'), 'PAYMENT_VIEW')).toBe(false)
    expect(hasPermission(computeAccess(list, null), 'PAYMENT_VIEW')).toBe(false)
  })
  it('merges several assignments', () => {
    const a = computeAccess([org(['USER_VIEW']), branch('b1', ['USER_CREATE'])], 'b1')
    expect(hasAllPermissions(a, ['USER_VIEW', 'USER_CREATE'])).toBe(true)
  })
  it('never infers permissions from a role name', () => {
    const a = computeAccess([{ ...org([]), role: { name: 'ADMIN' } }], 'b1')
    expect(hasPermission(a, 'STUDENT_VIEW')).toBe(false)
    expect(a.all.size).toBe(0)
  })
  it('elevates only an organization-scoped built-in school owner', () => {
    const owner: AuthorizationAssignment = {
      assignmentId: 'owner',
      role: { name: 'SCHOOL_OWNER', systemRole: true },
      scope: { type: 'ORGANIZATION' },
      permissions: ['DASHBOARD_VIEW'],
    }
    const access = computeAccess([owner], 'b1')
    expect(hasPermission(access, 'ASSESSMENT_DEVICE_MANAGE')).toBe(true)
    expect(hasBroadPermission(access, 'STUDENT_UPDATE')).toBe(true)
    expect(hasSchoolWidePermission(access, 'SCHOOL_SETTINGS_UPDATE')).toBe(true)
    expect(hasAnyWithPrefix(access, ['ASSESSMENT_'])).toBe(true)
    expect(hasPermission(access, 'PARENT_PORTAL_VIEW')).toBe(false)
    expect(hasBroadPermission(access, 'PARENT_PORTAL_VIEW')).toBe(false)
    expect(hasSchoolWidePermission(access, 'PARENT_PORTAL_VIEW')).toBe(false)
    expect(hasAnyWithPrefix(access, ['PARENT_PORTAL_'])).toBe(false)
    expect(hasPermission(computeAccess([owner, org(['PARENT_PORTAL_VIEW'])], 'b1'), 'PARENT_PORTAL_VIEW')).toBe(true)
  })
  it('keeps school owner elevation when the UI role focus filters assignments', () => {
    const focusedAwayFromOwner = computeAccess([], 'b1', true)
    expect(hasPermission(focusedAwayFromOwner, 'FINANCIAL_REPORT_VIEW')).toBe(true)
    expect(hasSchoolWidePermission(focusedAwayFromOwner, 'SCHOOL_SETTINGS_UPDATE')).toBe(true)
  })
  it('does not elevate a name-matched custom role or branch-scoped owner role', () => {
    const namedCustomRole: AuthorizationAssignment = {
      ...org([]),
      role: { name: 'SCHOOL_OWNER', systemRole: false },
    }
    const branchOwner: AuthorizationAssignment = {
      ...branch('owner-branch', []),
      role: { name: 'SCHOOL_OWNER', systemRole: true },
    }
    expect(hasPermission(computeAccess([namedCustomRole], 'b1'), 'STUDENT_VIEW')).toBe(false)
    expect(hasPermission(computeAccess([branchOwner], 'owner-branch'), 'STUDENT_VIEW')).toBe(false)
  })
  it('keeps resource-scoped permissions separate from broad ones', () => {
    const a = computeAccess([scoped(['ATTENDANCE_MARK'])], 'b1')
    expect(hasPermission(a, 'ATTENDANCE_MARK')).toBe(true)
    expect(hasBroadPermission(a, 'ATTENDANCE_MARK')).toBe(false)
  })
  it('also recognises the older class/section/subject fields', () => {
    expect(hasBroadPermission(computeAccess([legacyScoped(['ATTENDANCE_MARK'])], 'b1'), 'ATTENDANCE_MARK')).toBe(false)
  })
  it('treats an assignment with an empty resources list as broad', () => {
    const a: AuthorizationAssignment = { assignmentId: 'e', scope: { type: 'BRANCH', branch: { id: 'b1', name: 'b1' }, resources: [] }, permissions: ['ATTENDANCE_MARK'] }
    expect(hasBroadPermission(computeAccess([a], 'b1'), 'ATTENDANCE_MARK')).toBe(true)
  })
  it('a broad assignment wins over a scoped one for the same code', () => {
    const a = computeAccess([scoped(['ATTENDANCE_MARK']), org(['ATTENDANCE_MARK'])], 'b1')
    expect(hasBroadPermission(a, 'ATTENDANCE_MARK')).toBe(true)
  })
})

describe('school-wide permissions', () => {
  it('counts only organization-level roles', () => {
    const a = computeAccess([org(['ROLE_UPDATE']), branch('b1', ['ROLE_DELETE'])], 'b1')
    expect(hasSchoolWidePermission(a, 'ROLE_UPDATE')).toBe(true)
    expect(hasSchoolWidePermission(a, 'ROLE_DELETE')).toBe(false)
    expect(hasPermission(a, 'ROLE_DELETE')).toBe(true)
  })
  it('a campus-only role never satisfies a school-wide check', () => {
    expect(hasSchoolWidePermission(computeAccess([branch('b1', ['ROLE_UPDATE'])], 'b1'), 'ROLE_UPDATE')).toBe(false)
  })
})

describe('role focus (UI only)', () => {
  const assignments = [org(['USER_VIEW']), branch('b1', ['STUDENT_VIEW'])]
  it('shows every assignment when nothing is focused', () => {
    expect(visibleAssignments(assignments, null)).toBe(assignments)
  })
  it('shows only the selected assignment', () => {
    expect(visibleAssignments(assignments, 'o')).toEqual([assignments[0]])
  })
  it('an unknown assignment id leaves the portal with no permissions rather than leaking others', () => {
    expect(visibleAssignments(assignments, 'missing')).toEqual([])
  })
  it('filtered access only grants the focused role, but server enforcement is unchanged', () => {
    const a = computeAccess(visibleAssignments(assignments, 'b1'), 'b1')
    expect(hasPermission(a, 'STUDENT_VIEW')).toBe(true)
    expect(hasPermission(a, 'USER_VIEW')).toBe(false)
    expect(hasPermission(computeAccess(assignments, 'b1'), 'USER_VIEW')).toBe(true)
  })
})

describe('helpers', () => {
  const a = computeAccess([org(['STUDENT_VIEW', 'STUDENT_CREATE'])], null)
  it('hasAnyPermission', () => { expect(hasAnyPermission(a, ['X', 'STUDENT_VIEW'])).toBe(true); expect(hasAnyPermission(a, ['X'])).toBe(false) })
  it('hasAllPermissions', () => { expect(hasAllPermissions(a, ['STUDENT_VIEW', 'STUDENT_CREATE'])).toBe(true); expect(hasAllPermissions(a, ['STUDENT_VIEW', 'X'])).toBe(false) })
  it('hasAnyWithPrefix', () => { expect(hasAnyWithPrefix(a, ['STUDENT_'])).toBe(true); expect(hasAnyWithPrefix(a, ['FEE_'])).toBe(false) })
  it('missing metadata is never permission granted', () => {
    expect(hasPermission(computeAccess([{ assignmentId: 'x' }], 'b1'), 'STUDENT_VIEW')).toBe(false)
  })
})
