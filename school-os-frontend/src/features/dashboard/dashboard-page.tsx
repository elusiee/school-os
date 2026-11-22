import { Link } from '@tanstack/react-router'
import { ArrowRight, GraduationCap, Users } from 'lucide-react'
import { NAV, navItemApplies } from '@/app/navigation'
import { useBranches } from '@/app/workspace'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { assignmentAppliesToBranch } from '@/lib/permissions/effective'
import { useAuth } from '@/stores/auth'
import { useSummary } from '@/lib/api/generated/endpoints/dashboard-controller/dashboard-controller'
import { useGetMyChildSummariesCrossBranch, useGetMyChildrenCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import { ParentCalendarBanner } from '@/features/parents/parent-calendar-banner'
import { ParentChildCard } from '@/features/parents/parent-child-card'
import { ParentFamilySnapshot } from '@/features/parents/parent-family-snapshot'
import { ParentPerformanceSummary } from '@/features/parents/parent-performance-summary'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import type { AuthorizationAssignment, ParentChildSummaryResponse } from '@/lib/api/generated/model'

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

function ParentDashboard() {
  const user = useAuth((s) => s.user)!
  const slug = useAuth((s) => s.tenantSlug)!
  const { allows } = usePermissions()
  // The dedicated endpoint is relationship-scoped. The child-list endpoint stays as a rolling-deploy fallback.
  const summaries = useGetMyChildSummariesCrossBranch({ query: { retry: false } })
  const fallback = useGetMyChildrenCrossBranch({ query: { retry: false, enabled: summaries.isError } })
  const rows = (summaries.data ?? (summaries.isError ? fallback.data : undefined) ?? []) as ParentChildSummaryResponse[]
  const loading = summaries.isPending || (summaries.isError && fallback.isPending)
  const error = summaries.isError && fallback.isError ? fallback.error : undefined
  const onRetry = () => { void summaries.refetch(); if (summaries.isError) void fallback.refetch() }
  const areas = NAV.flatMap((g) => g.items
    .filter((i) => i.path !== '' && navItemApplies(i, true) && (i.audience === 'parent' || allows(i.rule)))
    .map((i) => ({ ...i, group: g.label })))

  return (
    <>
      <PageHeader
        title={`${greeting()}, ${user.firstName || 'there'}`}
        description="Only children linked to your account appear here, across every campus of this school."
      />

      <ParentCalendarBanner />
      <ParentFamilySnapshot children={rows} loading={loading} />

      <section aria-labelledby="performance" className="mb-8">
        <div className="mb-3 flex items-center justify-between gap-3">
          <h2 id="performance" className="text-sm font-semibold text-ink">Performance summary</h2>
          <Link to={`/${slug}/report-cards` as never} className="inline-flex items-center gap-1 text-sm font-medium text-brand hover:underline">
            Report cards <ArrowRight className="h-4 w-4" aria-hidden />
          </Link>
        </div>
        {error ? <ErrorState error={error} onRetry={onRetry} />
          : loading ? <Card className="p-5"><Skeleton className="h-24 w-full" /></Card>
            : <ParentPerformanceSummary children={rows} />}
      </section>

      <section aria-labelledby="children" className="mb-8">
        <div className="mb-3 flex items-center justify-between gap-3">
          <h2 id="children" className="text-sm font-semibold text-ink">My children</h2>
          <Link to={`/${slug}/children` as never} className="inline-flex items-center gap-1 text-sm font-medium text-brand hover:underline">
            View children <ArrowRight className="h-4 w-4" aria-hidden />
          </Link>
        </div>
        {error ? <ErrorState error={error} onRetry={onRetry} />
          : loading ? <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">{[0, 1].map((i) => <Card key={i} className="p-5"><Skeleton className="h-5 w-32" /><Skeleton className="mt-3 h-4 w-24" /></Card>)}</div>
            : rows.length === 0 ? (
              <Card className="p-5">
                <EmptyState title="No children linked yet" description="Ask the school office to link your account to your child's record." />
              </Card>
            ) : (
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {rows.map((child) => <ParentChildCard key={child.studentProfileId} child={child} showScheduleLink={false} />)}
              </div>
            )}
      </section>

      <section aria-labelledby="jump">
        <h2 id="jump" className="mb-3 text-sm font-semibold text-ink">Child information</h2>
        {areas.length === 0 ? (
          <Card className="p-5 text-sm text-ink-2">No child information is available for your account yet.</Card>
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
    </>
  )
}

function StaffDashboard() {
  const user = useAuth((s) => s.user)!
  const slug = useAuth((s) => s.tenantSlug)!
  const assignments = useAuth((s) => s.assignments)
  const { active } = useBranches()
  const { allows, has } = usePermissions()
  const canSeeSummary = has('DASHBOARD_VIEW')
  const summary = useSummary({ query: { enabled: canSeeSummary } })
  const applicable = assignments.filter((a) => assignmentAppliesToBranch(a, active?.id ?? null))
  const areas = NAV.flatMap((g) => g.items.filter((i) => i.path !== '' && navItemApplies(i, false) && allows(i.rule)).map((i) => ({ ...i, group: g.label })))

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

export function DashboardPage() {
  const isParentPortal = useIsParentPortal()
  return isParentPortal ? <ParentDashboard /> : <StaffDashboard />
}
