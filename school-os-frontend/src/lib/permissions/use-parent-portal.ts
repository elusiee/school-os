import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'

/**
 * Parent Portal mode is determined by the currently active (focused) permission grants.
 * Backend authorization still enforces real assignments and permissions.
 * - If no assignment is actively focused (null) → not Parent Portal (default admin/school view for multi-role users).
 */
export function useIsParentPortal() {
  const assignments = useAuth((s) => s.assignments) ?? []
  const activeAssignmentId = useWorkspace((s) => s.activeAssignmentId)

  if (!activeAssignmentId) return false

  const active = assignments.find((a) => a.assignmentId === activeAssignmentId)
  if (!active) return false

  return (active.permissions ?? []).includes('PARENT_PORTAL_VIEW')
}
