import { useMemo, type ReactNode } from 'react'
import { useAdminAuth } from '@/stores/auth'
import type { AdminPermissionCode } from './codes'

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

    for (const assignment of (assignments ?? []) as any[]) {
      // Check role code or name for super admin privileges
      const roleCode = (assignment.roleCode ?? assignment.role?.code ?? '').toString()
      const roleName = (assignment.roleName ?? assignment.role?.name ?? '').toString()
      if (
        roleCode.toUpperCase().includes('SUPER_ADMIN') ||
        roleName.toUpperCase().includes('SUPER_ADMIN') ||
        roleCode.toUpperCase() === 'SUPERADMIN'
      ) {
        superAdmin = true
      }

      if (Array.isArray(assignment.permissions)) {
        for (const p of assignment.permissions) {
          const code = typeof p === 'string' ? p : p?.code
          if (code) {
            set.add(code)
            if (code === '*' || code === 'SUPER_ADMIN' || code === 'ADMIN_ALL' || code === 'ALL') {
              superAdmin = true
            }
          }
        }
      }
    }
    return { isSuperAdmin: superAdmin, permissions: set }
  }, [assignments])

  return useMemo(() => {
    const has = (code: AdminPermissionCode) => isSuperAdmin || permissions.has(code)
    const hasAny = (codes: readonly AdminPermissionCode[]) => isSuperAdmin || codes.some((c) => permissions.has(c))
    const hasAll = (codes: readonly AdminPermissionCode[]) => isSuperAdmin || codes.every((c) => permissions.has(c))

    return {
      permissions,
      isSuperAdmin,
      has,
      hasAny,
      hasAll,
      allows: (rule?: AdminRule) => {
        if (!rule || isSuperAdmin) return true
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

