import { createContext, useCallback, useContext, useLayoutEffect, useMemo, useState, type ReactNode } from 'react'
import { Navigate } from '@tanstack/react-router'
import { useAuth } from '@/stores/auth'
import { useWorkspace, readRememberedAssignment, readRememberedBranch } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { bootstrapClient } from '@/lib/api/query-client'
import { useGetCampuses } from '@/lib/api/generated/endpoints/branch-controller/branch-controller'
import { assignmentAppliesToBranch } from '@/lib/permissions/effective'
import { ScopedQueryProvider } from './scoped-query'
import { Splash } from '@/components/layout/splash'
import { usePreloaderHold, usePreloaderOptional } from '@/features/settings/preloader-context'
import { ErrorState } from '@/components/ui/states'

export interface BranchOption { id: string; name: string; isDefault: boolean; code?: string }
export interface RoleOption { id: string; roleName: string; scopeLabel: string }

/** Pure role-resolution logic (testable). Prioritizes stored > remembered > single-applicable assignment. */
export function resolveRoleId(params: {
  status: string
  slug: string | null
  userId: string | null
  roles: Array<{ id: string } | null | undefined>
  storedRole: string | null
  rememberedRole: string | null
}): string | null {
  const { status, slug, userId, roles, storedRole, rememberedRole } = params
  if (status !== 'authenticated' || !slug || !userId) return null
  if (storedRole && roles.some((r) => r && r.id === storedRole)) return storedRole
  if (rememberedRole && roles.some((r) => r && r.id === rememberedRole)) return rememberedRole
  if (roles.length === 1 && roles[0]?.id) return roles[0].id
  return null
}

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
  // All hooks must execute unconditionally and in the same order on every render.
  const status = useAuth((s) => s.status)
  const slug = useAuth((s) => s.tenantSlug)
  const user = useAuth((s) => s.user)
  const assignments = useAuth((s) => s.assignments) ?? []
  const stored = useWorkspace((s) => s.activeBranchId)
  const storedRole = useWorkspace((s) => s.activeAssignmentId)

  const assigned = useMemo<BranchOption[]>(() => {
    const seen = new Map<string, BranchOption>()
    for (const a of assignments) {
      if (!a) continue
      const b = a.scope?.branch
      if (a.scope?.type === 'BRANCH' && b && b.id && !seen.has(b.id)) seen.set(b.id, { id: b.id, name: b.name ?? 'Branch', isDefault: false, code: (b as { code?: string })?.code })
    }
    return [...seen.values()]
  }, [assignments])

  const orgWide = assignments.some((a) => a?.scope?.type === 'ORGANIZATION')

  const campuses = useGetCampuses(
    { query: { retry: false, enabled: status === 'authenticated' && Boolean(slug && user) } },
    bootstrapClient,
  )

  const branches = useMemo<BranchOption[]>(() => {
    const fromApi = (campuses.data ?? [])
      .filter((b) => b && b.id)
      .map((b) => ({ id: String(b!.id), name: b!.name ?? 'Branch', isDefault: !!b!.isDefault, code: b!.code ?? undefined }))
    if (orgWide) return fromApi.length ? fromApi : assigned
    const allowed = new Set(assigned.map((b) => b.id))
    const restricted = fromApi.filter((b) => allowed.has(b.id))
    return restricted.length ? restricted : assigned
  }, [campuses.data, orgWide, assigned])

  const resolvedId = useMemo(() => {
    if (status !== 'authenticated' || !slug || !user) return null
    if (stored && branches.some((b) => b && b.id === stored)) return stored
    const remembered = readRememberedBranch(slug, user.id)
    return (branches.find((b) => b && b.id === remembered) ?? branches.find((b) => b && b.isDefault) ?? branches.find((b) => b && b.id))?.id ?? null
  }, [status, stored, branches, slug, user])

  const roles = useMemo<RoleOption[]>(() => {
    if (status !== 'authenticated') return []
    const seen = new Map<string, RoleOption>()
    for (const a of assignments) {
      if (!a?.assignmentId) continue
      if (!assignmentAppliesToBranch(a, resolvedId)) continue
      const scopeLabel = a.scope?.type === 'ORGANIZATION' ? 'All campuses' : (a.scope?.branch?.name ?? 'Branch')
      seen.set(a.assignmentId, { id: a.assignmentId, roleName: a.role?.name ?? 'Unknown role', scopeLabel })
    }
    return [...seen.values()]
  }, [status, assignments, resolvedId])

  const resolvedRoleId = useMemo(() => {
    return resolveRoleId({
      status,
      slug,
      userId: user?.id ?? null,
      roles,
      storedRole,
      rememberedRole: status === 'authenticated' && slug && user ? readRememberedAssignment(slug, user.id, resolvedId) : null,
    })
  }, [status, storedRole, roles, slug, user, resolvedId])

  const scopeKey = status === 'authenticated' && slug && user ? `${slug}|${user.id}|${resolvedId ?? 'none'}` : `blocked|${slug ?? 'none'}`
  const [appliedKey, setAppliedKey] = useState<string | null>(null)
  const preloader = usePreloaderOptional()
  const waitingForOrganizationBranches = status === 'authenticated' && orgWide && campuses.isPending
  const waitingWorkspace = status === 'idle' || status === 'restoring' || !slug || !user || waitingForOrganizationBranches
  const switchingBranch = !waitingWorkspace && status !== 'anonymous' && appliedKey !== scopeKey

  usePreloaderHold('workspace', waitingWorkspace || switchingBranch)

  useLayoutEffect(() => {
    if (status !== 'authenticated' || !slug || !user) {
      setAppliedKey('blocked')
      return
    }
    scope.setBranchId(resolvedId)
    if (resolvedId !== useWorkspace.getState().activeBranchId) useWorkspace.getState().setActiveBranch(slug, user.id, resolvedId)
    if (resolvedRoleId !== useWorkspace.getState().activeAssignmentId) {
      useWorkspace.getState().setActiveAssignment(slug, user.id, resolvedId, resolvedRoleId)
    }
    setAppliedKey(scopeKey)
  }, [status, scopeKey, resolvedId, resolvedRoleId, slug, user])

  const switchBranch = useCallback((id: string) => {
    if (status !== 'authenticated' || !slug || !user) return
    useWorkspace.getState().setActiveBranch(slug, user.id, id)
  }, [status, slug, user])

  const switchRole = useCallback((id: string | null) => {
    if (status !== 'authenticated' || !slug || !user) return
    useWorkspace.getState().setActiveAssignment(slug, user.id, resolvedId, id)
  }, [status, slug, user, resolvedId])

  const activeRole = roles.find((r) => r && r.id === resolvedRoleId) ?? null
  const value = useMemo<WorkspaceCtx>(
    () => ({ branches, active: branches.find((b) => b && b.id === resolvedId) ?? null, orgWide, switchBranch, roles, activeRole, switchRole }),
    [branches, resolvedId, orgWide, switchBranch, roles, activeRole, switchRole],
  )

  // Conditional renders only after all hooks.
  if (status === 'anonymous') {
    const current = typeof window !== 'undefined' ? `${window.location.pathname}${window.location.search}${window.location.hash}` : ''
    const loginTo = slug ? `/${slug}/login` : '/login'
    return (
      <Navigate
        to={loginTo as never}
        search={slug && current.startsWith(`/${slug}/`) ? ({ redirect: current } as never) : ({} as never)}
        replace
      />
    )
  }
  if (waitingWorkspace) {
    return preloader?.effective.enabled ? null : <Splash label="Loading workspace..." />
  }
  if (!orgWide && assigned.length === 0 && campuses.isError) return <div className="p-6"><ErrorState error={campuses.error} onRetry={() => campuses.refetch()} /></div>
  if (appliedKey !== scopeKey) return preloader?.effective.enabled ? null : <Splash label="Switching branch" />

  return (
    <Ctx.Provider value={value}>
      <ScopedQueryProvider scopeKey={scopeKey}>{children}</ScopedQueryProvider>
    </Ctx.Provider>
  )
}
