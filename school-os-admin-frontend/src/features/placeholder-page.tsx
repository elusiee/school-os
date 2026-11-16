import { PageHeader } from '@/components/ui/states'
import { Card, Badge } from '@/components/ui/primitives'
import { ForbiddenPage } from '@/components/layout/forbidden'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import type { AdminNavItem } from '@/app/navigation'

export function AdminRouteGuard({
  item,
  children,
}: {
  item: AdminNavItem
  children: React.ReactNode
}) {
  const { allows } = useAdminPermissions()
  if (!allows(item.rule)) {
    return <ForbiddenPage description={`Access requires authority: ${item.rule?.permission ?? item.rule?.any?.join(', ')}`} />
  }
  return <>{children}</>
}

export function PlaceholderPage({ item }: { item: AdminNavItem }) {
  const Icon = item.icon
  const permissions = item.rule?.permission ? [item.rule.permission] : item.rule?.any ?? []

  return (
    <div>
      <PageHeader
        title={item.label}
        description={item.purpose}
        actions={
          <div className="flex gap-1.5 flex-wrap">
            {permissions.map((p) => (
              <Badge key={p} tone="brand">
                {p}
              </Badge>
            ))}
          </div>
        }
      />

      <Card className="flex flex-col items-center justify-center p-12 text-center">
        <div className="mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-surface-2 text-brand">
          <Icon className="h-7 w-7" />
        </div>
        <h2 className="text-base font-semibold text-ink">{item.label} Module</h2>
        <p className="mt-1 max-w-md text-sm text-ink-2">
          {item.purpose ?? 'Platform administration capabilities.'}
        </p>
        <div className="mt-6 rounded-lg border border-line bg-surface-2 px-4 py-2.5 text-xs text-ink-3">
          Foundation initialized. API hooks generated and ready for business feature implementation.
        </div>
      </Card>
    </div>
  )
}

