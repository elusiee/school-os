import { describe, it, expect, beforeEach } from 'vitest'
import { renderHook } from '@testing-library/react'
import { useIsParentPortal } from '../use-parent-portal'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'

describe('useIsParentPortal', () => {
  beforeEach(() => {
    useAuth.setState({ assignments: [], status: 'authenticated', user: null, organizationId: null, error: null, twoFactor: null, tenantSlug: null })
    useWorkspace.setState({ activeAssignmentId: null, activeBranchId: null })
  })

  it('returns false when no active assignment (null) -> administrative mode', () => {
    useAuth.setState({
      assignments: [
        { assignmentId: 'a1', role: { id: 'r1', name: 'SCHOOL_OWNER', description: null, systemRole: true }, permissions: ['DASHBOARD_VIEW'], scope: { type: 'ORGANIZATION' } } as any,
      ],
    })
    useWorkspace.setState({ activeAssignmentId: null })
    const { result } = renderHook(() => useIsParentPortal())
    expect(result.current).toBe(false)
  })

  it('returns true when the active assignment has PARENT_PORTAL_VIEW', () => {
    useAuth.setState({
      assignments: [
        { assignmentId: 'p1', role: { id: 'rp', name: 'PARENT', description: null, systemRole: true }, permissions: ['PARENT_PORTAL_VIEW', 'ACADEMIC_SESSION_VIEW'], scope: { type: 'ORGANIZATION' } } as any,
      ],
    })
    useWorkspace.setState({ activeAssignmentId: 'p1' })
    const { result } = renderHook(() => useIsParentPortal())
    expect(result.current).toBe(true)
  })

  it('does not infer Parent Portal mode from the role name alone', () => {
    useAuth.setState({
      assignments: [
        { assignmentId: 'p1', role: { id: 'rp', name: 'PARENT', description: null, systemRole: true }, permissions: ['ACADEMIC_SESSION_VIEW'], scope: { type: 'ORGANIZATION' } } as any,
      ],
    })
    useWorkspace.setState({ activeAssignmentId: 'p1' })
    const { result } = renderHook(() => useIsParentPortal())
    expect(result.current).toBe(false)
  })

  it('returns true when active custom role has PARENT_PORTAL_VIEW -> Parent Portal mode', () => {
    useAuth.setState({
      assignments: [
        { assignmentId: 'c1', role: { id: 'rc', name: 'CustomRole', description: null, systemRole: false }, permissions: ['PARENT_PORTAL_VIEW'], scope: { type: 'ORGANIZATION' } } as any,
      ],
    })
    useWorkspace.setState({ activeAssignmentId: 'c1' })
    const { result } = renderHook(() => useIsParentPortal())
    expect(result.current).toBe(true)
  })

  it('returns false when active assignment id is stale/invalid -> safe administrative fallback', () => {
    useAuth.setState({
      assignments: [
        { assignmentId: 'p1', role: { id: 'rp', name: 'PARENT', description: null, systemRole: true }, permissions: ['PARENT_PORTAL_VIEW'], scope: { type: 'ORGANIZATION' } } as any,
      ],
    })
    useWorkspace.setState({ activeAssignmentId: 'does-not-exist' })
    const { result } = renderHook(() => useIsParentPortal())
    expect(result.current).toBe(false)
  })
})
