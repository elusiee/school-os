import { createContext, useCallback, useContext, useLayoutEffect, useMemo, useState, type ReactNode } from 'react'
import { useAuth } from '@/stores/auth'
import { useWorkspace, readRememberedBranch } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { bootstrapClient } from '@/lib/api/query-client'
import { useGetCampuses } from '@/lib/api/generated/endpoints/branch-controller/branch-controller'
import { ScopedQueryProvider } from './scoped-query'
import { Splash } from '@/components/layout/splash'
import { ErrorState } from '@/components/ui/states'

export interface BranchOption { id: string; name: string; isDefault: boolean; code?: string }
interface WorkspaceCtx {
  branches: BranchOption[]
  active: BranchOption | null
  /** true when the user holds an organization-wide assignment (can work in any branch) */
  orgWide: boolean
  switchBranch: (id: string) => void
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
 */
export function WorkspaceProvider({ children }: { children: ReactNode }) {
  const slug = useAuth((s) => s.tenantSlug)!
  const user = useAuth((s) => s.user)!
  const assignments = useAuth((s) => s.assignments)
  const stored = useWorkspace((s) => s.activeBranchId)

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

  const scopeKey = `${slug}|${user.id}|${resolvedId ?? 'none'}`
  const [appliedKey, setAppliedKey] = useState<string | null>(null)

  useLayoutEffect(() => {
    scope.setBranchId(resolvedId)
    if (resolvedId !== useWorkspace.getState().activeBranchId) useWorkspace.getState().setActiveBranch(slug, user.id, resolvedId)
    setAppliedKey(scopeKey)
  }, [scopeKey, resolvedId, slug, user.id])

  const switchBranch = useCallback((id: string) => useWorkspace.getState().setActiveBranch(slug, user.id, id), [slug, user.id])
  const value = useMemo<WorkspaceCtx>(
    () => ({ branches, active: branches.find((b) => b.id === resolvedId) ?? null, orgWide, switchBranch }),
    [branches, resolvedId, orgWide, switchBranch],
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
