import type { ReactNode } from 'react'
import { Link } from '@tanstack/react-router'
import { Lock, ArrowUpRight } from 'lucide-react'
import { usePlan } from '@/lib/api/subscription'
import { scope } from '@/lib/tenant/scope'
import { Card, Badge } from '@/components/ui/primitives'
import { Skeleton } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'

/**
 * Whole-feature lockout. Use for resource-heavy areas that a plan can switch off.
 * A missing/unknown resource fails open; an existing disabled flag locks the area.
 */
export function PlanFeatureGate({
  resource,
  label,
  children,
}: {
  resource: string
  label: string
  children: ReactNode
}) {
  const plan = usePlan()
  if (plan.isLoading) {
    return <Card className="p-5"><Skeleton className="h-40 w-full" /></Card>
  }
  if (plan.allows(resource)) return <>{children}</>

  const slug = scope.getSlug() ?? ''
  return (
    <Card className="mx-auto max-w-xl p-8 text-center">
      <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-surface-2 text-ink-3">
        <Lock className="h-6 w-6" aria-hidden />
      </div>
      <h2 className="text-lg font-semibold text-ink">Not included in your plan</h2>
      <p className="mt-2 text-sm text-ink-2">
        {label} is not available on your current plan. Upgrade your subscription to unlock it.
      </p>
      <div className="mt-5 flex justify-center gap-2">
        <Badge tone="warn">Locked by plan</Badge>
        <Link to={`/${slug}/subscription` as never}>
          <Button size="sm"><ArrowUpRight className="h-4 w-4" /> View plans</Button>
        </Link>
      </div>
    </Card>
  )
}
