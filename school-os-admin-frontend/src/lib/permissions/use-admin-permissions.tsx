import { useMemo, type ReactNode } from 'react'
import { useAdminAuth } from '@/stores/auth'
import { isKnownAdminPermission, type AdminPermissionCode } from './codes'

export interface AdminRule {
  permission?: AdminPermissionCode
  any?: readonly AdminPermissionCode[]
  all?: readonly AdminPermissionCode[]
}

export function useAdminPermissions() {
  const assignments = useAdminAuth((s) => s.assignments)

  const { isSuperAdmin, permissions } = useMemo(() => {
    const set = new Set<string>()

    let superAdmin = false

    for (const assignment of assignments ?? []) {
      if (assignment.roleCode === 'SUPER_ADMIN') superAdmin = true
      for (const permission of assignment.permissions) {
        if (isKnownAdminPermission(permission.code)) set.add(permission.code)
      }
    }
    return { isSuperAdmin: superAdmin, permissions: set }
  }, [assignments])

  return useMemo(() => {
    const has = (code: AdminPermissionCode) => permissions.has(code)
    const hasAny = (codes: readonly AdminPermissionCode[]) => codes.some((c) => permissions.has(c))
    const hasAll = (codes: readonly AdminPermissionCode[]) => codes.every((c) => permissions.has(c))

    return {
      permissions,
      isSuperAdmin,
      has,
      hasAny,
      hasAll,
      allows: (rule?: AdminRule) => {
        if (!rule) return true
        if (rule.permission && !has(rule.permission)) return false
        if (rule.any && !hasAny(rule.any)) return false
        if (rule.all && !hasAll(rule.all)) return false
        return true
      },
    }
  }, [permissions, isSuperAdmin])
}

export function Can({
  children,
  fallback = null,
  ...rule
}: AdminRule & { children: ReactNode; fallback?: ReactNode }) {
  const { allows } = useAdminPermissions()
  return <>{allows(rule) ? children : fallback}</>
}

