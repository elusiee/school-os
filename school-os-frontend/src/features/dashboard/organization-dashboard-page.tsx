import { Link } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import {
  AlertTriangle, ArrowRight, BookOpen, Building2, CalendarDays, CheckCircle2, GraduationCap, Layers, School, Users, UserCog,
} from 'lucide-react'
import { api } from '@/lib/api/client'
import type { PermissionCode } from '@/lib/permissions/codes'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

interface OrganizationOverview {
  organizationId: string
  organizationName: string
  users: number
  students: number
  branches: number
  classes: number
  classSections: number
  subjects: number
  activeTerms: number
  archivedUsers: number
  archivedStudents: number
  currentSession: { id: string; name: string; startDate: string; endDate: string; activeTerm: string | null } | null
  studentsByBranch: { id: string; name: string; students: number; isDefault: boolean }[]
  recentTerms: { id: string; name: string; status: string; sessionName: string; startDate: string; endDate: string }[]
  alerts: string[]
}

const nf = new Intl.NumberFormat()

const QUICK_ACTIONS: { label: string; to: string; code: PermissionCode; icon: typeof Users }[] = [
  { label: 'Sessions & terms', to: '/academics/sessions', code: 'ACADEMIC_SESSION_VIEW', icon: CalendarDays },
  { label: 'Students', to: '/students', code: 'STUDENT_VIEW', icon: GraduationCap },
  { label: 'Campuses', to: '/admin/branches', code: 'BRANCH_VIEW', icon: Building2 },
  { label: 'People & access', to: '/admin/users', code: 'USER_VIEW', icon: Users },
]

function Donut({ slices }: { slices: { label: string; value: number; color: string }[] }) {
  const total = slices.reduce((sum, s) => sum + s.value, 0)
  let offset = 0
  const radius = 54
  const circumference = 2 * Math.PI * radius
  return (
    <div className="flex items-center gap-6">
      <svg viewBox="0 0 140 140" className="h-36 w-36 shrink-0" role="img" aria-label="Students by campus">
        <circle cx="70" cy="70" r={radius} fill="none" stroke="var(--brand-soft)" strokeWidth="16" />
        {total > 0 && slices.map((slice) => {
          const length = (slice.value / total) * circumference
          const dash = `${length} ${circumference - length}`
          const element = (
            <circle key={slice.label} cx="70" cy="70" r={radius} fill="none" stroke={slice.color} strokeWidth="16"
              strokeDasharray={dash} strokeDashoffset={-offset} transform="rotate(-90 70 70)" />
          )
          offset += length
          return element
        })}
        <text x="70" y="66" textAnchor="middle" className="fill-ink text-xl font-semibold">{nf.format(total)}</text>
        <text x="70" y="84" textAnchor="middle" className="fill-ink-3 text-[10px] uppercase tracking-wide">Students</text>
      </svg>
      <ul className="min-w-0 flex-1 space-y-2 text-sm">
        {slices.length === 0 && <li className="text-ink-3">No campuses yet.</li>}
        {slices.map((slice) => (
          <li key={slice.label} className="flex items-center justify-between gap-3">
            <span className="flex min-w-0 items-center gap-2"><span className="h-2.5 w-2.5 shrink-0 rounded-full" style={{ background: slice.color }} />{slice.label}</span>
            <span className="tabular-nums text-ink-2">{nf.format(slice.value)}</span>
          </li>
        ))}
      </ul>
    </div>
  )
}

function Stat({ label, value, hint, icon: Icon }: { label: string; value: number; hint?: string; icon: typeof Users }) {
  return (
    <Card className="p-4">
      <div className="flex items-start justify-between gap-2">
        <p className="text-xs uppercase tracking-wide text-ink-3">{label}</p>
        <Icon className="h-4 w-4 text-brand" aria-hidden />
      </div>
      <p className="mt-2 text-2xl font-semibold tabular-nums text-ink">{nf.format(value)}</p>
      {hint && <p className="mt-1 text-xs text-ink-3">{hint}</p>}
    </Card>
  )
}

export function OrganizationDashboardPage() {
  const { has } = usePermissions()
  const overview = useQuery({
    queryKey: ['organization-overview'],
    queryFn: async () => (await api.get<OrganizationOverview>('/dashboard/organization-overview')).data,
    retry: false,
  })
  const data = overview.data

  const slices = (data?.studentsByBranch ?? []).map((branch, index) => ({
    label: `${branch.name}${branch.isDefault ? ' (Main)' : ''}`,
    value: branch.students,
    color: ['var(--brand)', '#6366f1', '#f59e0b', '#ec4899', '#14b8a6', '#8b5cf6'][index % 6],
  }))

  return (
    <div className="space-y-6">
      <PageHeader
        title={data ? `${data.organizationName} at a glance` : 'Organization overview'}
        description="One place to see the whole school: people, academics, campuses and the things that need attention."
        actions={data?.currentSession ? <Badge tone="brand">{data.currentSession.name}{data.currentSession.activeTerm ? ` · ${data.currentSession.activeTerm}` : ' · no active term'}</Badge> : undefined}
      />

      {overview.isPending && <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">{[0, 1, 2, 3].map((i) => <Skeleton key={i} className="h-28" />)}</div>}
      {overview.isError && <ErrorState error={overview.error} onRetry={() => overview.refetch()} />}
      {overview.isSuccess && !data && <EmptyState title="No organization data available" />}

      {data && (
        <>
          {data.alerts.length > 0 && (
            <Card className="border-warn/30 bg-warn-soft p-4">
              <p className="flex items-center gap-2 text-sm font-semibold text-ink"><AlertTriangle className="h-4 w-4 text-warn" aria-hidden /> Needs attention</p>
              <ul className="mt-2 list-inside list-disc space-y-1 text-sm text-ink-2">{data.alerts.map((a) => <li key={a}>{a}</li>)}</ul>
            </Card>
          )}

          <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Stat label="Students" value={data.students} hint={data.archivedStudents ? `${data.archivedStudents} archived` : undefined} icon={GraduationCap} />
            <Stat label="Users" value={data.users} hint={data.archivedUsers ? `${data.archivedUsers} archived` : undefined} icon={Users} />
            <Stat label="Campuses" value={data.branches} icon={Building2} />
            <Stat label="Active terms" value={data.activeTerms} hint={data.currentSession ? `in ${data.currentSession.name}` : 'no current session'} icon={CalendarDays} />
            <Stat label="Classes" value={data.classes} icon={School} />
            <Stat label="Class sections" value={data.classSections} icon={Layers} />
            <Stat label="Subjects" value={data.subjects} icon={BookOpen} />
            <Stat label="Staff view" value={has('STAFF_VIEW') ? data.users : 0} hint={has('STAFF_VIEW') ? undefined : 'STAFF_VIEW not granted'} icon={UserCog} />
          </section>

          <section className="grid gap-4 lg:grid-cols-2">
            <Card className="p-5">
              <h2 className="text-base font-semibold text-ink">Students by campus</h2>
              <p className="mt-1 text-xs text-ink-3">Where your students are concentrated.</p>
              <div className="mt-5"><Donut slices={slices} /></div>
            </Card>
            <Card className="p-5">
              <h2 className="text-base font-semibold text-ink">Recent terms</h2>
              <p className="mt-1 text-xs text-ink-3">The academic periods currently in use across sessions.</p>
              <ul className="mt-4 space-y-3">
                {data.recentTerms.length === 0 && <li className="text-sm text-ink-3">No terms recorded yet.</li>}
                {data.recentTerms.map((term) => (
                  <li key={term.id} className="flex items-center justify-between gap-3 border-b border-line pb-2 text-sm last:border-0 last:pb-0">
                    <span className="min-w-0"><span className="font-medium text-ink">{term.name}</span><span className="block truncate text-xs text-ink-3">{term.sessionName}</span></span>
                    <Badge tone={term.status === 'ACTIVE' ? 'brand' : 'neutral'}>{term.status.replace('_', ' ')}</Badge>
                  </li>
                ))}
              </ul>
            </Card>
          </section>

          <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {QUICK_ACTIONS.filter((item) => has(item.code)).map((item) => (
              <Link key={item.to} to={item.to} className="group">
                <Card className="flex h-full items-center justify-between gap-3 p-4 transition hover:border-brand/40">
                  <span className="flex items-center gap-3"><item.icon className="h-5 w-5 text-brand" aria-hidden /><span className="text-sm font-medium text-ink">{item.label}</span></span>
                  <ArrowRight className="h-4 w-4 text-ink-3 transition group-hover:translate-x-0.5" aria-hidden />
                </Card>
              </Link>
            ))}
          </section>

          {data.activeTerms === 1 && <p className="flex items-center gap-2 text-sm text-ink-3"><CheckCircle2 className="h-4 w-4 text-brand" aria-hidden /> Term lifecycle is healthy: exactly one active term.</p>}
        </>
      )}
    </div>
  )
}
