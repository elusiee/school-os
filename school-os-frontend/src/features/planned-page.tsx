import { Hammer } from 'lucide-react'
import { itemEntitlements, navItemApplies, type NavItem } from '@/app/navigation'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { useSchoolEntitlements } from '@/lib/api/subscription'
import type { EntitlementCode } from '@/lib/permissions/entitlements'
import { ForbiddenPage } from '@/components/layout/forbidden'
import { SubscriptionRestrictedPage } from '@/features/subscription/plan-gate'
import { PageHeader } from '@/components/ui/states'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'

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
  const { allows } = usePermissions()
  const isParentPortal = useIsParentPortal()
  const entitlements = useSchoolEntitlements()
  if (!navItemApplies(item, isParentPortal) || (item.audience !== 'parent' && !allows(item.rule))) return <ForbiddenPage />
  const status = planStatus(item, entitlements)
  if (status === 'loading') return <PlanLoading />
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
  const { allows } = usePermissions()
  const isParentPortal = useIsParentPortal()
  const entitlements = useSchoolEntitlements()
  const rbacAllowed = navItemApplies(item, isParentPortal) && (item.audience === 'parent' || allows(item.rule))
  if (!rbacAllowed) return <ForbiddenPage />
  const status = planStatus(item, entitlements)
  if (status === 'loading') return <PlanLoading />
  if (status === 'restricted') return <SubscriptionRestrictedPage code={requiredCodes(item)[0]} />
  return <>{children}</>
}
