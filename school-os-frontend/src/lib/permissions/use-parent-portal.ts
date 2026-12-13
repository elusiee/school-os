import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'

/**
 * Parent Portal mode is determined by the currently active (focused) role assignment.
 * - If a PARENT role assignment is active → Parent Portal.
 * - If a custom role assignment that includes PARENT_PORTAL_VIEW is active → preserve existing behaviour.
 * - If no assignment is actively focused (null) → not Parent Portal (default admin/school view for multi-role users).
 * Backend authorization still enforces real assignments and permissions.
 */
export function useIsParentPortal() {
  const assignments = useAuth((s) => s.assignments) ?? []
  const activeAssignmentId = useWorkspace((s) => s.activeAssignmentId)

  if (!activeAssignmentId) return false

  const active = assignments.find((a) => a.assignmentId === activeAssignmentId)
  if (!active) return false

  const roleName = (active.role?.name ?? '').trim().toUpperCase()
  if (roleName === 'PARENT') return true

  const perms = active.permissions ?? []
  if (perms.includes('PARENT_PORTAL_VIEW')) return true

  return false
}
