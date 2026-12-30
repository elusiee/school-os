import { Hammer } from 'lucide-react'
import { Navigate } from '@tanstack/react-router'
import { itemEntitlements, navItemApplies, navItemPermissionAllowed, type NavItem } from '@/app/navigation'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { useSchoolEntitlements } from '@/lib/api/subscription'
import type { EntitlementCode } from '@/lib/permissions/entitlements'
import { ForbiddenPage } from '@/components/layout/forbidden'
import { SubscriptionRestrictedPage } from '@/features/subscription/plan-gate'
import { ErrorState, PageHeader } from '@/components/ui/states'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { useAuth } from '@/stores/auth'
import { usePreloaderHold, usePreloaderOptional } from '@/features/settings/preloader-context'
import { useMyAssessmentInvigilationSessions } from '@/lib/api/assessment-devices'

/** Plan codes required by an item. Empty means the item is plan-independent. */
function requiredCodes(item: NavItem): readonly EntitlementCode[] {
  return itemEntitlements(item)
}

function planStatus(item: NavItem, entitlements: ReturnType<typeof useSchoolEntitlements>) {
  const codes = requiredCodes(item)
  if (codes.length === 0) return 'open' as const
  if (entitlements.isLoading) return 'loading' as const
  if (!entitlements.ready || !codes.every((code) => entitlements.allows(code))) return 'restricted' as const
  return 'open' as const
}

function PlanLoading() {
  return <Card className="p-5"><Skeleton className="h-40 w-full" /></Card>
}

/** Honest placeholder for screens that arrive in a later phase. Still permission-guarded. */
export function PlannedPage({ item }: { item: NavItem }) {
  const authStatus = useAuth((s) => s.status)
  const slug = useAuth((s) => s.tenantSlug)
  const { allows } = usePermissions()
  const isParentPortal = useIsParentPortal()
  const entitlements = useSchoolEntitlements()
  const preloader = usePreloaderOptional()
  if (authStatus === 'anonymous') {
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
  if (!navItemApplies(item, isParentPortal) || (item.audience !== 'parent' && !allows(item.rule))) return <ForbiddenPage />
  const status = planStatus(item, entitlements)
  if (status === 'loading') return preloader?.effective.enabled ? null : <PlanLoading />
  if (status === 'restricted') return <SubscriptionRestrictedPage code={requiredCodes(item)[0]} />
  return (
    <>
      <PageHeader title={item.label} description={item.purpose} actions={<Badge tone="warn">Planned · Phase {item.phase}</Badge>} />
      <Card className="flex flex-col items-center px-6 py-14 text-center">
        <div className="mb-3 rounded-full bg-surface-2 p-3 text-ink-3"><Hammer className="h-6 w-6" aria-hidden /></div>
        <p className="font-medium text-ink">This screen is not built yet</p>
        <p className="mt-1 max-w-sm text-sm text-ink-2">It is part of Phase {item.phase}. The access rules are already in place, so you only see it if you're allowed to.</p>
      </Card>
    </>
  )
}

/** Blocks a screen the user has no permission for, even if they type its address by hand. */
export function RouteGuard({ item, children }: { item: NavItem; children: React.ReactNode }) {
  const status = useAuth((s) => s.status)
  const slug = useAuth((s) => s.tenantSlug)
  const { allows } = usePermissions()
  const isParentPortal = useIsParentPortal()
  const entitlements = useSchoolEntitlements()
  const preloader = usePreloaderOptional()
  const planStatusResult = planStatus(item, entitlements)
  const hasItemPermission = item.audience === 'parent' || allows(item.rule)
  const shouldCheckAssignedSessions = status === 'authenticated'
    && item.assignedInvigilatorAccess === true
    && !hasItemPermission
    && planStatusResult !== 'restricted'
  const assignedSessions = useMyAssessmentInvigilationSessions(shouldCheckAssignedSessions)
  usePreloaderHold('entitlements', planStatusResult === 'loading')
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
  const rbacAllowed = navItemPermissionAllowed(
    item,
    isParentPortal,
    allows,
    (assignedSessions.data?.length ?? 0) > 0,
  )
  if (!rbacAllowed && shouldCheckAssignedSessions && assignedSessions.isPending) return <PlanLoading />
  if (!rbacAllowed && shouldCheckAssignedSessions && assignedSessions.isError) {
    return <ErrorState error={assignedSessions.error} onRetry={() => void assignedSessions.refetch()} />
  }
  if (!rbacAllowed) return <ForbiddenPage />
  if (planStatusResult === 'loading') return preloader?.effective.enabled ? null : <PlanLoading />
  if (planStatusResult === 'restricted') return <SubscriptionRestrictedPage code={requiredCodes(item)[0]} />
  return <>{children}</>
}
