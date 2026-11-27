import { createContext, useCallback, useContext, useLayoutEffect, useMemo, useState, type ReactNode } from 'react'
import { useAuth } from '@/stores/auth'
import { useWorkspace, readRememberedAssignment, readRememberedBranch } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { bootstrapClient } from '@/lib/api/query-client'
import { useGetCampuses } from '@/lib/api/generated/endpoints/branch-controller/branch-controller'
import { assignmentAppliesToBranch } from '@/lib/permissions/effective'
import { ScopedQueryProvider } from './scoped-query'
import { Splash } from '@/components/layout/splash'
import { ErrorState } from '@/components/ui/states'

export interface BranchOption { id: string; name: string; isDefault: boolean; code?: string }
export interface RoleOption { id: string; roleName: string; scopeLabel: string }
interface WorkspaceCtx {
  branches: BranchOption[]
  active: BranchOption | null
  /** true when the user holds an organization-wide assignment (can work in any branch) */
  orgWide: boolean
  switchBranch: (id: string) => void
  /** UI-only role focus: roles that apply to the active branch */
  roles: RoleOption[]
  activeRole: RoleOption | null
  switchRole: (id: string | null) => void
}
const Ctx = createContext<WorkspaceCtx | null>(null)
export const useBranches = () => {
  const v = useContext(Ctx)
  if (!v) throw new Error('useBranches must be used inside WorkspaceProvider')
  return v
}

/**
 * Decides the active branch and mounts everything below it in a cache that belongs to that branch only.
 * Children are not rendered until the branch is applied to the HTTP client, so no request is
 * ever sent with the wrong (or a missing) X-Active-Branch.
 *
 * Role focus is deliberately UI-only: it changes what this portal shows, never what the server enforces.
 */
export function WorkspaceProvider({ children }: { children: ReactNode }) {
  const slug = useAuth((s) => s.tenantSlug)!
  const user = useAuth((s) => s.user)!
  const assignments = useAuth((s) => s.assignments)
  const stored = useWorkspace((s) => s.activeBranchId)
  const storedRole = useWorkspace((s) => s.activeAssignmentId)

  const orgWide = assignments.some((a) => a.scope?.type === 'ORGANIZATION')
  const assigned = useMemo<BranchOption[]>(() => {
    const seen = new Map<string, BranchOption>()
    for (const a of assignments) {
      const b = a.scope?.branch
      if (a.scope?.type === 'BRANCH' && b?.id && !seen.has(b.id)) seen.set(b.id, { id: b.id, name: b.name ?? 'Branch', isDefault: false, code: (b as { code?: string })?.code })
    }
    return [...seen.values()]
  }, [assignments])

  const campuses = useGetCampuses({ query: { retry: false } }, bootstrapClient)

  const branches = useMemo<BranchOption[]>(() => {
    const fromApi = (campuses.data ?? []).filter((b) => b.id).map((b) => ({ id: b.id!, name: b.name ?? 'Branch', isDefault: !!b.isDefault, code: b.code ?? undefined }))
    if (orgWide) return fromApi.length ? fromApi : assigned
    const allowed = new Set(assigned.map((b) => b.id))
    const restricted = fromApi.filter((b) => allowed.has(b.id))
    return restricted.length ? restricted : assigned
  }, [campuses.data, orgWide, assigned])

  const resolvedId = useMemo(() => {
    if (stored && branches.some((b) => b.id === stored)) return stored
    const remembered = readRememberedBranch(slug, user.id)
    return (branches.find((b) => b.id === remembered) ?? branches.find((b) => b.isDefault) ?? branches[0])?.id ?? null
  }, [stored, branches, slug, user.id])

  // Roles that can actually be used in the active branch. Organization-wide
  // assignments appear in every branch; branch assignments only in their own.
  const roles = useMemo<RoleOption[]>(() => {
    const seen = new Map<string, RoleOption>()
    for (const a of assignments) {
      if (!a.assignmentId || !assignmentAppliesToBranch(a, resolvedId)) continue
      const scopeLabel = a.scope?.type === 'ORGANIZATION'
        ? 'All campuses'
        : (a.scope?.branch?.name ?? 'Branch')
      seen.set(a.assignmentId, {
        id: a.assignmentId,
        roleName: a.role?.name ?? 'Unknown role',
        scopeLabel,
      })
    }
    return [...seen.values()]
  }, [assignments, resolvedId])

  const resolvedRoleId = useMemo(() => {
    if (storedRole && roles.some((r) => r.id === storedRole)) return storedRole
    const remembered = readRememberedAssignment(slug, user.id, resolvedId)
    return remembered && roles.some((r) => r.id === remembered) ? remembered : null
  }, [storedRole, roles, slug, user.id, resolvedId])

  const scopeKey = `${slug}|${user.id}|${resolvedId ?? 'none'}`
  const [appliedKey, setAppliedKey] = useState<string | null>(null)

  useLayoutEffect(() => {
    scope.setBranchId(resolvedId)
    if (resolvedId !== useWorkspace.getState().activeBranchId) useWorkspace.getState().setActiveBranch(slug, user.id, resolvedId)
    if (resolvedRoleId !== useWorkspace.getState().activeAssignmentId) {
      useWorkspace.getState().setActiveAssignment(slug, user.id, resolvedId, resolvedRoleId)
    }
    setAppliedKey(scopeKey)
  }, [scopeKey, resolvedId, resolvedRoleId, slug, user.id])

  const switchBranch = useCallback((id: string) => useWorkspace.getState().setActiveBranch(slug, user.id, id), [slug, user.id])
  const switchRole = useCallback(
    (id: string | null) => useWorkspace.getState().setActiveAssignment(slug, user.id, resolvedId, id),
    [slug, user.id, resolvedId]
  )
  const activeRole = roles.find((r) => r.id === resolvedRoleId) ?? null
  const value = useMemo<WorkspaceCtx>(
    () => ({ branches, active: branches.find((b) => b.id === resolvedId) ?? null, orgWide, switchBranch, roles, activeRole, switchRole }),
    [branches, resolvedId, orgWide, switchBranch, roles, activeRole, switchRole],
  )

  // Organization-wide users need the branch list before anything else. Branch-only users already know theirs.
  if (orgWide && campuses.isPending) return <Splash label="Loading your workspace" />
  if (!orgWide && assigned.length === 0 && campuses.isError) return <div className="p-6"><ErrorState error={campuses.error} onRetry={() => campuses.refetch()} /></div>
  if (appliedKey !== scopeKey) return <Splash label="Switching branch" />

  return (
    <Ctx.Provider value={value}>
      <ScopedQueryProvider scopeKey={scopeKey}>{children}</ScopedQueryProvider>
    </Ctx.Provider>
  )
}
