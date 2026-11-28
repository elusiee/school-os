import type { ReactNode } from 'react'
import { Lock, ArrowUpRight } from 'lucide-react'
import { useSchoolEntitlements } from '@/lib/api/subscription'
import { scope } from '@/lib/tenant/scope'
import type { EntitlementCode } from '@/lib/permissions/entitlements'
import { ENTITLEMENT_LABELS } from '@/lib/permissions/entitlements'
import { Card, Badge, Skeleton } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { PageHeader } from '@/components/ui/states'

/** Shown when RBAC allowed the route but the organisation's plan does not. */
export function SubscriptionRestrictedPage({ code }: { code?: EntitlementCode }) {
  const slug = scope.getSlug() ?? ''
  const label = code ? ENTITLEMENT_LABELS[code] : 'This feature'
  return (
    <>
      <PageHeader title="Not included in your plan" description="Your organisation's current subscription does not permit this area." />
      <Card className="mx-auto max-w-xl p-8 text-center">
        <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-surface-2 text-ink-3">
          <Lock className="h-6 w-6" aria-hidden />
        </div>
        <h2 className="text-lg font-semibold text-ink">{label} is locked by your plan</h2>
        <p className="mt-2 text-sm text-ink-2">
          Your user account may have permission, but the school subscription does not include this feature.
          Check your plan to see what is available.
        </p>
        <div className="mt-5 flex justify-center gap-2">
          <Badge tone="warn">Subscription restriction</Badge>
          <Button asChild size="sm">
            <a href={`/${slug}/subscription`}><ArrowUpRight className="h-4 w-4" /> View plan</a>
          </Button>
        </div>
      </Card>
    </>
  )
}

/** Gate a single action or area. Missing, loading or inactive data fails closed. */
export function PlanFeatureGate({
  resource,
  children,
}: {
  resource: EntitlementCode
  children: ReactNode
}) {
  const entitlements = useSchoolEntitlements()
  if (!entitlements.ready) {
    return <Card className="p-5"><Skeleton className="h-40 w-full" /></Card>
  }
  if (entitlements.allows(resource)) return <>{children}</>
  return <SubscriptionRestrictedPage code={resource} />
}
