import { useAuth } from '@/stores/auth'
import { usePermissions } from './use-permissions'

/**
 * True only for a relationship-scoped parent portal identity.
 *
 * Access is driven by the dedicated PARENT_PORTAL_VIEW permission. The role-name check is a
 * compatibility fallback for sessions issued before the migration, not the primary gate.
 */
export function useIsParentPortal() {
  const { hasSchoolWide } = usePermissions()
  const assignments = useAuth((s) => s.assignments)

  const hasPortalPermission = hasSchoolWide('PARENT_PORTAL_VIEW')
  const legacyParentRole = assignments.some(
    (a) => a.scope?.type === 'ORGANIZATION' && a.role?.name?.trim().toUpperCase() === 'PARENT',
  )

  return hasPortalPermission || (!hasPortalPermission && legacyParentRole)
}
