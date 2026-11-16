import { Link } from '@tanstack/react-router'
import { ArrowRight, GraduationCap, Users } from 'lucide-react'
import { NAV } from '@/app/navigation'
import { useBranches } from '@/app/workspace'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { assignmentAppliesToBranch } from '@/lib/permissions/effective'
import { useAuth } from '@/stores/auth'
import { useSummary } from '@/lib/api/generated/endpoints/dashboard-controller/dashboard-controller'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { ErrorState, PageHeader } from '@/components/ui/states'
import type { AuthorizationAssignment } from '@/lib/api/generated/model'

const greeting = () => { const h = new Date().getHours(); return h < 12 ? 'Good morning' : h < 17 ? 'Good afternoon' : 'Good evening' }
const nf = new Intl.NumberFormat()

function Stat({ label, value, icon: Icon, loading }: { label: string; value?: number; icon: typeof Users; loading: boolean }) {
  return (
    <Card className="flex items-center gap-4 p-5">
      <div className="rounded-xl bg-brand-soft p-3 text-brand"><Icon className="h-5 w-5" aria-hidden /></div>
      <div>
        <p className="text-sm text-ink-2">{label}</p>
        {loading ? <Skeleton className="mt-1.5 h-7 w-16" /> : <p className="text-2xl font-semibold tabular-nums text-ink">{value === undefined ? '-' : nf.format(value)}</p>}
      </div>
    </Card>
  )
}

/** Plain-language description of where an assignment applies. Role names are labels only, never used for access. */
function describeScope(a: AuthorizationAssignment): string {
  const s = a.scope
  const where = s?.type === 'ORGANIZATION' ? 'Whole school' : s?.branch?.name ?? 'This branch'
  const limits = s?.resources?.length ?? 0
  return limits > 0 ? `${where}, limited to ${limits} specific ${limits === 1 ? 'item' : 'items'} (classes, subjects or students)` : where
}

export function DashboardPage() {
  const user = useAuth((s) => s.user)!
  const slug = useAuth((s) => s.tenantSlug)!
  const assignments = useAuth((s) => s.assignments)
  const { active } = useBranches()
  const { allows, has } = usePermissions()
  const canSeeSummary = has('DASHBOARD_VIEW')
  const summary = useSummary({ query: { enabled: canSeeSummary } })
  const applicable = assignments.filter((a) => assignmentAppliesToBranch(a, active?.id ?? null))
  const areas = NAV.flatMap((g) => g.items.filter((i) => i.path !== '' && allows(i.rule)).map((i) => ({ ...i, group: g.label })))

  return (
    <>
      <PageHeader title={`${greeting()}, ${user.firstName || 'there'}`} description={active ? `You're working in ${active.name}. Everything on screen belongs to this branch.` : undefined} />

      <section aria-labelledby="overview" className={canSeeSummary ? 'mb-8' : 'hidden'}>
        <h2 id="overview" className="sr-only">Overview</h2>
        {!canSeeSummary ? null : summary.isError ? (
          <ErrorState error={summary.error} onRetry={() => summary.refetch()} />
        ) : (
          <div className="grid gap-4 sm:grid-cols-2">
            <Stat label="Students" value={summary.data?.students} icon={GraduationCap} loading={summary.isPending} />
            <Stat label="People with accounts" value={summary.data?.users} icon={Users} loading={summary.isPending} />
          </div>
        )}
      </section>

      <div className="grid gap-6 lg:grid-cols-[1.4fr_1fr]">
        <section aria-labelledby="jump">
          <h2 id="jump" className="mb-3 text-sm font-semibold text-ink">Where to next</h2>
          {areas.length === 0 ? (
            <Card className="p-5 text-sm text-ink-2">Nothing is assigned to you in this branch yet. A school administrator can give you access.</Card>
          ) : (
            <div className="grid gap-3 sm:grid-cols-2">
              {areas.slice(0, 8).map((i) => (
                <Link key={i.path} to={`/${slug}${i.path}` as never} className="group flex items-center gap-3 rounded-card border border-line bg-surface p-4 transition-colors hover:border-brand">
                  <i.icon className="h-5 w-5 text-brand" aria-hidden />
                  <div className="min-w-0 flex-1"><p className="truncate text-sm font-medium text-ink">{i.label}</p><p className="truncate text-xs text-ink-3">{i.group}</p></div>
                  <ArrowRight className="h-4 w-4 text-ink-3 transition-transform group-hover:translate-x-0.5" aria-hidden />
                </Link>
              ))}
            </div>
          )}
        </section>

        <section aria-labelledby="access">
          <h2 id="access" className="mb-3 text-sm font-semibold text-ink">Your access here</h2>
          <Card className="divide-y divide-line">
            {applicable.length === 0 && <p className="p-4 text-sm text-ink-2">No access applies to this branch.</p>}
            {applicable.map((a) => (
              <div key={a.assignmentId} className="space-y-1 p-4">
                <div className="flex items-center justify-between gap-2">
                  <p className="text-sm font-medium text-ink">{a.role?.name ?? 'Access'}</p>
                  <Badge tone={a.scope?.type === 'ORGANIZATION' ? 'brand' : 'neutral'}>{a.scope?.type === 'ORGANIZATION' ? 'School-wide' : 'Branch'}</Badge>
                </div>
                <p className="text-xs text-ink-2">{describeScope(a)}</p>
                <p className="text-xs text-ink-3">{a.permissions?.length ?? 0} permissions</p>
              </div>
            ))}
          </Card>
        </section>
      </div>
    </>
  )
}
