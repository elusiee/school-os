import { Hammer } from 'lucide-react'
import type { NavItem } from '@/app/navigation'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { ForbiddenPage } from '@/components/layout/forbidden'
import { PageHeader } from '@/components/ui/states'
import { Badge, Card } from '@/components/ui/primitives'

/** Honest placeholder for screens that arrive in a later phase. Still permission-guarded. */
export function PlannedPage({ item }: { item: NavItem }) {
  const { allows } = usePermissions()
  if (!allows(item.rule)) return <ForbiddenPage />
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
  return allows(item.rule) ? <>{children}</> : <ForbiddenPage />
}
