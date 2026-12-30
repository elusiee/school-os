import { useMemo, type ReactNode } from 'react'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { computeAccess, hasAllPermissions, hasAnyPermission, hasAnyWithPrefix, hasBroadPermission, hasPermission, hasSchoolWidePermission, isSchoolOwnerAssignment, visibleAssignments } from './effective'

export interface Rule {
  /** needs this exact permission */
  permission?: string
  /** needs at least one of these */
  any?: readonly string[]
  /** needs all of these */
  all?: readonly string[]
  /** needs at least one permission that starts with one of these (module-level) */
  prefix?: readonly string[]
  /** needs this permission from an organization-scoped assignment */
  schoolWide?: string
  /** needs at least one of these permissions from an organization-scoped assignment */
  schoolWideAny?: readonly string[]
}

export function usePermissions() {
  const assignments = useAuth((s) => s.assignments)
  const branchId = useWorkspace((s) => s.activeBranchId)
  const activeAssignmentId = useWorkspace((s) => s.activeAssignmentId)
  const focused = useMemo(
    () => visibleAssignments(assignments, activeAssignmentId),
    [assignments, activeAssignmentId]
  )
  const isSchoolOwner = useMemo(
    () => assignments.some(isSchoolOwnerAssignment),
    [assignments]
  )
  const access = useMemo(
    () => computeAccess(focused, branchId, isSchoolOwner),
    [focused, branchId, isSchoolOwner]
  )
  return useMemo(() => {
    const has = (code: string) => hasPermission(access, code)
    const hasAny = (codes: readonly string[]) => hasAnyPermission(access, codes)
    const hasAll = (codes: readonly string[]) => hasAllPermissions(access, codes)
    const hasPrefix = (prefixes: readonly string[]) => hasAnyWithPrefix(access, prefixes)
    return {
      access, has, hasAny, hasAll, hasPrefix,
      /** true when the permission is not limited to specific classes or subjects */
      hasBroad: (code: string) => hasBroadPermission(access, code),
      /** true when the permission comes from a school-wide role (the backend ignores campus-only roles for a few operations) */
      hasSchoolWide: (code: string) => hasSchoolWidePermission(access, code),
      /** Based on real assignments, not the UI-only role focus. */
      isSchoolOwner,
      /** A rule with no conditions is open to any signed-in user. An empty rule never hides anything by accident. */
      allows: (rule?: Rule) => {
        if (!rule) return true
        if (rule.permission && !has(rule.permission)) return false
        if (rule.any && !hasAny(rule.any)) return false
        if (rule.all && !hasAll(rule.all)) return false
        if (rule.prefix && !hasPrefix(rule.prefix)) return false
        if (rule.schoolWide && !hasSchoolWidePermission(access, rule.schoolWide)) return false
        if (rule.schoolWideAny && !rule.schoolWideAny.some((code) => hasSchoolWidePermission(access, code))) return false
        return true
      },
    }
  }, [access, isSchoolOwner])
}

/** Show children only when the rule passes. UX only: the backend still enforces every request. */
export function Can({ children, fallback = null, ...rule }: Rule & { children: ReactNode; fallback?: ReactNode }) {
  const { allows } = usePermissions()
  return <>{allows(rule) ? children : fallback}</>
}
