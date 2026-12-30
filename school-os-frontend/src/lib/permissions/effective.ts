import type { AuthorizationAssignment } from '@/lib/api/generated/model'
import { PERMISSION_CODES } from './codes'

/**
 * What the signed-in user can do in the ACTIVE branch.
 * Built from permission codes the backend returned, with a separate flag for the
 * built-in organization-scoped SCHOOL_OWNER role.
 *  - organization-wide assignments apply in every branch
 *  - branch assignments apply only in their own branch
 *  - resource-scoped assignments (class / section / subject) grant the permission, but only for
 *    those resources, so they are tracked separately in `broad`.
 */
export interface Access {
  /** every permission held, scoped or not */
  all: ReadonlySet<string>
  /** permissions held without a resource restriction */
  broad: ReadonlySet<string>
  /** permissions held through a school-wide (organization) role, not only a campus role */
  org: ReadonlySet<string>
  /** Full school-admin presentation access for the built-in organization owner role. */
  schoolOwner: boolean
}

export const NO_ACCESS: Access = { all: new Set(), broad: new Set(), org: new Set(), schoolOwner: false }

export function isSchoolOwnerAssignment(a: AuthorizationAssignment): boolean {
  return a.role?.systemRole === true
    && a.role.name?.toUpperCase() === 'SCHOOL_OWNER'
    && a.scope?.type === 'ORGANIZATION'
}

/**
 * UI-only role focus. Selecting an assignment narrows what this portal shows and
 * navigates to; it never narrows what the server enforces. A null selection keeps
 * the union of every assignment, which is today's behaviour.
 */
export function visibleAssignments(
  assignments: readonly AuthorizationAssignment[],
  activeAssignmentId: string | null
): readonly AuthorizationAssignment[] {
  if (!activeAssignmentId) return assignments
  return assignments.filter((assignment) => assignment.assignmentId === activeAssignmentId)
}

export function assignmentAppliesToBranch(a: AuthorizationAssignment, branchId: string | null): boolean {
  const scope = a.scope
  if (!scope) return false
  if (scope.type === 'ORGANIZATION') return true
  return !!branchId && scope.branch?.id === branchId
}

/**
 * True when the assignment is limited to specific classes, subjects, students or similar.
 * The backend lists those limits in `scope.resources` (the classInfo, classSection and subject fields are never filled in).
 */
export function isResourceScoped(a: AuthorizationAssignment): boolean {
  const s = a.scope
  return (s?.resources?.length ?? 0) > 0 || !!(s?.classInfo || s?.classSection || s?.subject)
}

export function computeAccess(
  assignments: readonly AuthorizationAssignment[],
  branchId: string | null,
  schoolOwner = assignments.some(isSchoolOwnerAssignment)
): Access {
  const all = new Set<string>()
  const broad = new Set<string>()
  const org = new Set<string>()
  for (const a of assignments) {
    if (!assignmentAppliesToBranch(a, branchId)) continue
    const scoped = isResourceScoped(a)
    for (const code of a.permissions ?? []) {
      all.add(code)
      if (!scoped) broad.add(code)
      if (a.scope?.type === 'ORGANIZATION') org.add(code)
    }
  }
  return { all, broad, org, schoolOwner }
}

export const hasPermission = (access: Access, code: string) =>
  access.all.has(code) || (access.schoolOwner && code !== 'PARENT_PORTAL_VIEW')
export const hasAnyPermission = (access: Access, codes: readonly string[]) =>
  codes.some((code) => hasPermission(access, code))
export const hasAllPermissions = (access: Access, codes: readonly string[]) =>
  codes.every((code) => hasPermission(access, code))
/** True if the user holds any permission starting with one of the prefixes (module-level checks). */
export const hasAnyWithPrefix = (access: Access, prefixes: readonly string[]) => {
  if (access.schoolOwner && PERMISSION_CODES.some(
    (code) => code !== 'PARENT_PORTAL_VIEW' && prefixes.some((prefix) => code.startsWith(prefix))
  )) return true
  for (const code of access.all) if (prefixes.some((p) => code.startsWith(p))) return true
  return false
}
/** True only when the permission is not restricted to specific resources. */
export const hasBroadPermission = (access: Access, code: string) =>
  hasPermission(access, code) && (access.schoolOwner || access.broad.has(code))
/** True only when the permission comes from a school-wide role. A few operations (editing a role) ignore campus-only roles. */
export const hasSchoolWidePermission = (access: Access, code: string) =>
  hasPermission(access, code) && (access.schoolOwner || access.org.has(code))
