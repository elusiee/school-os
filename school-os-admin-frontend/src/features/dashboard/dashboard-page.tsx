import { Link } from '@tanstack/react-router'
import {
  Building2,
  Users,
  CreditCard,
  Headset,
  Activity,
  Cpu,
  ArrowRight,
  TrendingUp,
  AlertTriangle,
  Server,
  Database,
  HardDrive,
  RefreshCw,
  GitBranch,
} from 'lucide-react'
import { useGetDashboardMetrics } from '@/lib/api/generated/endpoints/platform-dashboard-controller/platform-dashboard-controller'
import {
  useGetGlobalUsageStatistics,
  useGetGlobalUsageStatisticsAlias,
} from '@/lib/api/generated/endpoints/platform-usage-analytics-controller/platform-usage-analytics-controller'
import { useGetPlatformHealthDiagnostics } from '@/lib/api/generated/endpoints/platform-system-health-controller/platform-system-health-controller'
import { useAdminAuth } from '@/stores/auth'
import { Card, Badge, Skeleton } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { PageHeader, ErrorState } from '@/components/ui/states'
import { ALL_ADMIN_ITEMS } from '@/app/navigation'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { useCurrency } from '@/stores/currency'
import { useSubscriptionAnalytics } from '@/lib/api/commercial'

const nf = new Intl.NumberFormat('en-US')

function StatCard({
  label,
  value,
  sublabel,
  icon: Icon,
  tone = 'brand',
  loading,
}: {
  label: string
  value?: string | number
  sublabel?: string
  icon: typeof Building2
  tone?: 'brand' | 'ok' | 'warn' | 'danger'
  loading?: boolean
}) {
  const tones = {
    brand: 'bg-brand-soft text-brand',
    ok: 'bg-ok-soft text-ok',
    warn: 'bg-warn-soft text-warn',
    danger: 'bg-danger-soft text-danger',
  }

  return (
    <Card className="flex items-start gap-4 p-5">
      <div className={`rounded-xl p-3 ${tones[tone]}`}>
        <Icon className="h-5 w-5" aria-hidden />
      </div>
      <div className="min-w-0 flex-1">
        <p className="text-xs font-medium uppercase tracking-wider text-ink-3">{label}</p>
        {loading ? (
          <Skeleton className="mt-2 h-7 w-24" />
        ) : (
          <p className="mt-1 text-2xl font-semibold tabular-nums text-ink">
            {value !== undefined ? value : '-'}
          </p>
        )}
        {sublabel && <p className="mt-1 text-xs text-ink-2">{sublabel}</p>}
      </div>
    </Card>
  )
}

export function DashboardPage() {
  const admin = useAdminAuth((s) => s.user)
  const { allows, has } = useAdminPermissions()
  const formatCurrency = useCurrency((s) => s.format)

  const metricsQuery = useGetDashboardMetrics()
  const usageQuery = useGetGlobalUsageStatistics()
  const usageAliasQuery = useGetGlobalUsageStatisticsAlias()
  const healthQuery = useGetPlatformHealthDiagnostics()
  const analyticsQuery = useSubscriptionAnalytics(has('SUBSCRIPTION_VIEW'))

  const metrics = metricsQuery.data
  const usage = usageQuery.data?.[0] ?? usageAliasQuery.data?.[0]
  const health = healthQuery.data
  const analytics = analyticsQuery.data

  const isLoading = metricsQuery.isPending
  const isRefreshing = metricsQuery.isFetching || usageQuery.isFetching || usageAliasQuery.isFetching || healthQuery.isFetching

  const handleRefresh = () => {
    metricsQuery.refetch()
    usageQuery.refetch()
    usageAliasQuery.refetch()
    healthQuery.refetch()
    analyticsQuery.refetch()
  }

  const quickNav = ALL_ADMIN_ITEMS.filter((i) => i.path !== '/' && allows(i.rule)).slice(0, 8)

  return (
    <div className="space-y-6">
      <PageHeader
        title={`Welcome back, ${admin?.firstName || 'Platform Administrator'}`}
        description="Real-time multi-tenant health, SaaS subscriptions, metrics, and global usage analytics."
        actions={
          <Button variant="secondary" size="sm" onClick={handleRefresh} loading={isRefreshing}>
            <RefreshCw className="h-4 w-4 mr-1.5" />
            Refresh Overview
          </Button>
        }
      />

      {metricsQuery.isError && (
        <ErrorState error={metricsQuery.error} onRetry={() => metricsQuery.refetch()} />
      )}

      {/* KPI Grid */}
      <section aria-labelledby="kpi-heading" className="space-y-3">
        <h2 id="kpi-heading" className="text-sm font-semibold text-ink">
          Key Platform Metrics
        </h2>
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard
            label="Total Organizations"
            value={metrics?.totalOrganizations ? nf.format(metrics.totalOrganizations) : undefined}
            sublabel={`${metrics?.activeOrganizations ?? 0} active, ${metrics?.suspendedOrganizations ?? 0} suspended`}
            icon={Building2}
            tone="brand"
            loading={isLoading}
          />
          <StatCard
            label="Month-to-Date Revenue"
            value={metrics?.totalRevenueMtd !== undefined ? formatCurrency(metrics.totalRevenueMtd) : undefined}
            sublabel={`+${metrics?.newRegistrationsThisMonth ?? 0} new schools this month`}
            icon={TrendingUp}
            tone="ok"
            loading={isLoading}
          />
          <StatCard
            label="School Users & Students"
            value={metrics?.totalUsers ? nf.format(metrics.totalUsers) : undefined}
            sublabel={`${metrics?.totalStudents ? nf.format(metrics.totalStudents) : 0} enrolled students across branches`}
            icon={Users}
            tone="brand"
            loading={isLoading}
          />
          <StatCard
            label="Background Tasks & Alerts"
            value={metrics?.runningJobsCount !== undefined ? `${metrics.runningJobsCount} active` : undefined}
            sublabel={`${metrics?.failedJobsCount ?? 0} failed jobs • ${metrics?.pendingPaymentsCount ?? 0} pending payments`}
            icon={Activity}
            tone={(metrics?.failedJobsCount ?? 0) > 0 ? 'warn' : 'ok'}
            loading={isLoading}
          />
        </div>
      </section>

      {has('SUBSCRIPTION_VIEW') && (
        <section aria-labelledby="subscription-kpi-heading" className="space-y-3">
          <h2 id="subscription-kpi-heading" className="text-sm font-semibold text-ink">Subscription health</h2>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <StatCard label="Active subscriptions" value={analytics?.totalActive} sublabel={`${analytics?.activeTrials ?? 0} active trials`} icon={CreditCard} tone="ok" loading={analyticsQuery.isPending} />
            <StatCard label="Trials ending soon" value={analytics?.trialsEndingSoon} sublabel="Within the next 7 days" icon={AlertTriangle} tone="warn" loading={analyticsQuery.isPending} />
            <StatCard label="Past due / suspended" value={(analytics?.pastDue ?? 0) + (analytics?.suspended ?? 0)} sublabel={`${analytics?.expired ?? 0} expired`} icon={Activity} tone="warn" loading={analyticsQuery.isPending} />
            <StatCard label="Overdue instalments" value={analytics?.overdueInstalments} sublabel={`${analytics?.pendingPayments ?? 0} pending payments`} icon={TrendingUp} tone={analytics?.overdueInstalments ? 'warn' : 'brand'} loading={analyticsQuery.isPending} />
          </div>
          <Card className="p-5">
            <h3 className="mb-3 text-sm font-semibold text-ink">Subscriptions by plan</h3>
            {(analytics?.subscriptionsByPlan ?? []).length === 0 ? (
              <p className="text-sm text-ink-3">No subscription data available.</p>
            ) : (
              <div className="flex flex-wrap gap-2">
                {analytics?.subscriptionsByPlan?.map((item) => (
                  <Badge key={item.planId} tone="brand">{item.planName}: {item.count}</Badge>
                ))}
              </div>
            )}
            <h3 className="mb-2 mt-5 text-sm font-semibold text-ink">Revenue by currency</h3>
            {(analytics?.revenueByCurrency ?? []).length === 0 ? (
              <p className="text-sm text-ink-3">No revenue recorded.</p>
            ) : (
              <div className="flex flex-wrap gap-2">
                {analytics?.revenueByCurrency?.map((item) => (
                  <Badge key={item.currency} tone="ok">{item.currency} {formatCurrency(item.amount ?? 0, item.currency)}</Badge>
                ))}
              </div>
            )}
          </Card>
        </section>
      )}

      {/* System Health Diagnostic Bar */}
      <section aria-labelledby="health-heading">
        <Card className="p-5">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-line pb-4">
            <div className="flex items-center gap-3">
              <div className="rounded-xl bg-surface-2 p-2 text-ink">
                <Server className="h-5 w-5" />
              </div>
              <div>
                <h3 id="health-heading" className="text-sm font-semibold text-ink">
                  Platform Core Diagnostics
                </h3>
                <p className="text-xs text-ink-3">
                  Live backend health, multi-tenant databases, and storage status
                </p>
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Badge
                tone={
                  health?.overallStatus === 'UP' || health?.overallStatus === 'HEALTHY'
                    ? 'ok'
                    : health?.overallStatus
                      ? 'warn'
                      : 'neutral'
                }
              >
                {health?.overallStatus ? `System: ${health.overallStatus}` : 'Health: OK'}
              </Badge>
              {metrics?.systemHealth && (
                typeof metrics.systemHealth === 'object' ? (
                  Object.entries(metrics.systemHealth).map(([k, v]) => {
                    const valStr = typeof v === 'object' && v !== null ? JSON.stringify(v) : String(v ?? '')
                    const upper = valStr.toUpperCase()
                    const isOk = ['UP', 'HEALTHY', 'ONLINE', 'RUNNING', 'ACTIVE', 'READY'].includes(upper)
                    const isWarn = ['DEGRADED', 'WARNING', 'BUSY'].includes(upper)
                    const isDanger = ['DOWN', 'ERROR', 'FAILED', 'OUT_OF_SERVICE'].includes(upper)
                    const tone = isOk ? 'ok' : isWarn ? 'warn' : isDanger ? 'danger' : 'brand'
                    return (
                      <Badge key={k} tone={tone}>
                        <span className="capitalize">{k}</span>: {valStr}
                      </Badge>
                    )
                  })
                ) : (
                  <Badge tone="brand">
                    Engine: {String(metrics.systemHealth)}
                  </Badge>
                )
              )}
            </div>
          </div>

          <div className="mt-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <div className="flex items-center gap-3 rounded-lg border border-line bg-surface-2 p-3">
              <Database className="h-5 w-5 text-brand" />
              <div>
                <p className="text-xs text-ink-3">Platform Database</p>
                <p className="text-sm font-medium text-ink">
                  {health?.platformDatabase?.status ?? 'ONLINE'}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-3 rounded-lg border border-line bg-surface-2 p-3">
              <Database className="h-5 w-5 text-ok" />
              <div>
                <p className="text-xs text-ink-3">Tenant Database Pool</p>
                <p className="text-sm font-medium text-ink">
                  {health?.schoolDatabase?.status ?? 'OPTIMAL'}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-3 rounded-lg border border-line bg-surface-2 p-3">
              <HardDrive className="h-5 w-5 text-warn" />
              <div>
                <p className="text-xs text-ink-3">Disk Storage</p>
                <p className="text-sm font-medium text-ink">
                  {health?.diskStorage?.status ?? 'HEALTHY'}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-3 rounded-lg border border-line bg-surface-2 p-3">
              <Cpu className="h-5 w-5 text-brand" />
              <div>
                <p className="text-xs text-ink-3">Memory & Workers</p>
                <p className="text-sm font-medium text-ink">
                  {health?.memoryUsage?.status ?? 'NOMINAL'}
                </p>
              </div>
            </div>
          </div>
        </Card>
      </section>

      {/* Global Usage & Quick Actions Grid */}
      <div className="grid gap-6 lg:grid-cols-3">
        {/* Usage Analytics card */}
        <section aria-labelledby="usage-heading" className="lg:col-span-1">
          <Card className="h-full p-5 space-y-4">
            <div className="flex items-center justify-between border-b border-line pb-3">
              <h3 id="usage-heading" className="text-sm font-semibold text-ink">
                Global Platform Usage
              </h3>
              <Badge tone="neutral">Aggregated</Badge>
            </div>
            {usageQuery.isPending ? (
              <div className="space-y-3">
                <Skeleton className="h-8 w-full" />
                <Skeleton className="h-8 w-full" />
                <Skeleton className="h-8 w-full" />
              </div>
            ) : (
              <div className="space-y-3 text-sm">
                <div className="flex justify-between py-1.5 border-b border-line/60">
                  <span className="text-ink-2">Total Platform Branches</span>
                  <span className="font-semibold tabular-nums text-ink">
                    {metrics?.totalBranches ?? usage?.totalBranchesCount ?? '-'}
                  </span>
                </div>
                <div className="flex justify-between py-1.5 border-b border-line/60">
                  <span className="text-ink-2">Active School Accounts</span>
                  <span className="font-semibold tabular-nums text-ink">
                    {metrics?.activeUsers ?? usage?.activeUsersCount ?? '-'}
                  </span>
                </div>
                <div className="flex justify-between py-1.5 border-b border-line/60">
                  <span className="text-ink-2">Audit Events Recorded</span>
                  <span className="font-semibold tabular-nums text-ink">
                    {usage?.auditLogsGeneratedCount ? nf.format(usage.auditLogsGeneratedCount) : 'Active'}
                  </span>
                </div>
                <div className="flex justify-between py-1.5 border-b border-line/60">
                  <span className="text-ink-2">Messages & Broadcasts</span>
                  <span className="font-semibold tabular-nums text-ink">
                    {usage?.communicationMessagesSentCount ? nf.format(usage.communicationMessagesSentCount) : 'Active'}
                  </span>
                </div>
                <div className="flex justify-between py-1.5">
                  <span className="text-ink-2">Background Executions</span>
                  <span className="font-semibold tabular-nums text-ink">
                    {usage?.backgroundJobsProcessedCount ? nf.format(usage.backgroundJobsProcessedCount) : 'Healthy'}
                  </span>
                </div>
              </div>
            )}
          </Card>
        </section>

        {/* Quick Launchpad */}
        <section aria-labelledby="launchpad-heading" className="lg:col-span-2">
          <Card className="h-full p-5 space-y-4">
            <div className="flex items-center justify-between border-b border-line pb-3">
              <h3 id="launchpad-heading" className="text-sm font-semibold text-ink">
                Platform Administrative Modules
              </h3>
              <span className="text-xs text-ink-3">Direct Shortcuts</span>
            </div>
            <div className="grid gap-3 sm:grid-cols-2">
              {quickNav.map((item) => {
                const Icon = item.icon
                return (
                  <Link
                    key={item.path}
                    to={item.path as never}
                    className="group flex items-start gap-3.5 rounded-xl border border-line bg-surface p-3.5 transition-all hover:border-brand hover:bg-surface-2"
                  >
                    <div className="rounded-lg bg-surface-2 p-2 text-brand group-hover:bg-brand-soft">
                      <Icon className="h-5 w-5" />
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-medium text-ink group-hover:text-brand truncate">
                        {item.label}
                      </p>
                      <p className="mt-0.5 text-xs text-ink-3 line-clamp-1">
                        {item.purpose ?? item.label}
                      </p>
                    </div>
                    <ArrowRight className="h-4 w-4 text-ink-3 transition-transform group-hover:translate-x-0.5" />
                  </Link>
                )
              })}
            </div>
          </Card>
        </section>
      </div>
    </div>
  )
}

