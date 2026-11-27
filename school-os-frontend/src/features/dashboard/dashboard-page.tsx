import { useMemo } from 'react'
import { Link } from '@tanstack/react-router'
import { ArrowRight, Bell, BookOpen, CalendarClock, ClipboardCheck, FileSpreadsheet, GraduationCap, School, Users } from 'lucide-react'
import { NAV, navItemApplies } from '@/app/navigation'
import { useBranches } from '@/app/workspace'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { assignmentAppliesToBranch, visibleAssignments } from '@/lib/permissions/effective'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { useSummary } from '@/lib/api/generated/endpoints/dashboard-controller/dashboard-controller'
import { useGetMyAssessments, useGetMyTimetable } from '@/lib/api/generated/endpoints/personal-schedule-controller/personal-schedule-controller'
import { useListSections, useListSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useSessionTerm } from '@/features/academics/options'
import { useUnreadNotificationCount } from '@/lib/api/notifications'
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
const DAY_NAMES = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY']
const todayName = () => DAY_NAMES[new Date().getDay()]
const todayIso = () => new Date().toISOString().slice(0, 10)
const hhmm = (value?: string) => value?.slice(0, 5) || ''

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
  const { active, roles, activeRole } = useBranches()
  const { allows, has, hasBroad } = usePermissions()
  const activeAssignmentId = useWorkspace((s) => s.activeAssignmentId)
  const canSeeStudents = has('STUDENT_VIEW')
  const canSeeUsers = has('USER_VIEW')
  const scopedStudents = canSeeStudents && !hasBroad('STUDENT_VIEW')
  const canSeeSummary = has('DASHBOARD_VIEW') && (canSeeStudents || canSeeUsers)
  const canTimetable = has('TIMETABLE_VIEW')
  const canAssessments = has('ASSESSMENT_SCHEDULE_VIEW')
  const canNotifications = has('NOTIFICATION_VIEW')
  const canSections = has('CLASS_SECTION_VIEW')
  const canSubjects = has('SUBJECT_VIEW')
  const summary = useSummary({ query: { enabled: canSeeSummary } })
  const st = useSessionTerm(canTimetable || canAssessments)
  const timetable = useGetMyTimetable({ termId: st.termId || undefined }, { query: { enabled: canTimetable } })
  const assessments = useGetMyAssessments({ termId: st.termId || undefined }, { query: { enabled: canAssessments } })
  const unread = useUnreadNotificationCount(canNotifications)
  const sections = useListSections(undefined, { query: { enabled: canSections } })
  const subjects = useListSubjects(undefined, { query: { enabled: canSubjects } })

  const todayLessons = useMemo(
    () => (timetable.data ?? []).flatMap((item) =>
      (item.entries ?? [])
        .filter((entry) => entry.dayOfWeek?.toUpperCase() === todayName())
        .map((entry) => ({ ...entry, section: item.classSectionName }))
    ),
    [timetable.data]
  )
  const upcomingAssessments = useMemo(
    () => (assessments.data ?? [])
      .filter((session) => (session.assessmentDate ?? '') >= todayIso())
      .sort((a, b) => (a.assessmentDate ?? '').localeCompare(b.assessmentDate ?? '')),
    [assessments.data]
  )
  const applicable = visibleAssignments(assignments, activeAssignmentId)
    .filter((a) => assignmentAppliesToBranch(a, active?.id ?? null))
  const areas = NAV.flatMap((g) => g.items.filter((i) => i.path !== '' && navItemApplies(i, false) && allows(i.rule)).map((i) => ({ ...i, group: g.label })))

  return (
    <>
      <PageHeader
        title={`${greeting()}, ${user.firstName || 'there'}`}
        description={active
          ? scopedStudents
            ? `Your work in ${active.name}. The numbers below cover the classes and subjects assigned to you.`
            : `You're working in ${active.name}. Everything on screen belongs to this branch.`
          : undefined}
        actions={roles.length > 1 ? <Badge tone={activeRole ? 'brand' : 'neutral'}>Viewing as {activeRole?.roleName ?? 'all roles'}</Badge> : undefined}
      />

      <section aria-labelledby="overview" className={canSeeSummary || canTimetable || canAssessments || canNotifications ? 'mb-8' : 'hidden'}>
        <h2 id="overview" className="sr-only">Overview</h2>
        {summary.isError ? (
          <ErrorState error={summary.error} onRetry={() => summary.refetch()} />
        ) : (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {canSeeStudents && (
              <Stat
                label={scopedStudents ? 'Students in your classes' : 'Students'}
                value={summary.data?.students}
                icon={GraduationCap}
                loading={summary.isPending}
              />
            )}
            {canSeeUsers && <Stat label="People with accounts" value={summary.data?.users} icon={Users} loading={summary.isPending} />}
            {canTimetable && <Stat label="Lessons today" value={todayLessons.length} icon={BookOpen} loading={timetable.isPending} />}
            {canAssessments && <Stat label="Upcoming assessments" value={upcomingAssessments.length} icon={CalendarClock} loading={assessments.isPending} />}
            {canNotifications && <Stat label="Unread alerts" value={unread.data?.count} icon={Bell} loading={unread.isPending} />}
          </div>
        )}
      </section>

      {(canTimetable || canSections || canSubjects) && (
        <div className="mb-6 grid gap-6 lg:grid-cols-2">
          {canTimetable && (
            <section aria-labelledby="today-teaching">
              <div className="mb-3 flex items-center justify-between gap-3">
                <h2 id="today-teaching" className="text-sm font-semibold text-ink">Today's teaching</h2>
                <Link to={`/${slug}/my-schedule` as never} className="flex items-center gap-1 text-xs font-medium text-brand hover:underline">
                  My schedule <ArrowRight className="h-3.5 w-3.5" aria-hidden />
                </Link>
              </div>
              <Card className="divide-y divide-line">
                {timetable.isPending ? (
                  <div className="space-y-2 p-4"><Skeleton className="h-5 w-full" /><Skeleton className="h-5 w-full" /></div>
                ) : todayLessons.length === 0 ? (
                  <p className="p-4 text-sm text-ink-2">No lessons are scheduled for today.</p>
                ) : (
                  todayLessons.slice(0, 5).map((entry, index) => (
                    <div key={entry.id ?? index} className="flex items-center gap-3 px-4 py-3">
                      <span className="w-16 shrink-0 text-xs font-medium tabular-nums text-ink-3">{hhmm(entry.startTime)}</span>
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-medium text-ink">{entry.subjectName ?? 'Lesson'}</p>
                        <p className="truncate text-xs text-ink-3">{[entry.section, entry.venueName].filter(Boolean).join(' · ')}</p>
                      </div>
                    </div>
                  ))
                )}
              </Card>
            </section>
          )}

          {(canSections || canSubjects) && (
            <section aria-labelledby="my-scope">
              <h2 id="my-scope" className="mb-3 text-sm font-semibold text-ink">Your classes and subjects</h2>
              <div className="grid gap-4 sm:grid-cols-2">
                {canSections && (
                  <Card className="p-4">
                    <div className="mb-2 flex items-center gap-2 text-sm font-medium text-ink"><School className="h-4 w-4 text-brand" aria-hidden />Class sections</div>
                    {sections.isPending ? <Skeleton className="h-5 w-24" /> : (sections.data ?? []).length === 0
                      ? <p className="text-xs text-ink-3">None assigned yet.</p>
                      : (
                        <ul className="space-y-1 text-xs text-ink-2">
                          {(sections.data ?? []).slice(0, 6).map((section) => (
                            <li key={section.id} className="truncate">{section.name}{section.className ? ` · ${section.className}` : ''}</li>
                          ))}
                          {(sections.data ?? []).length > 6 && <li className="text-ink-3">+{(sections.data ?? []).length - 6} more</li>}
                        </ul>
                      )}
                  </Card>
                )}
                {canSubjects && (
                  <Card className="p-4">
                    <div className="mb-2 flex items-center gap-2 text-sm font-medium text-ink"><BookOpen className="h-4 w-4 text-brand" aria-hidden />Subjects</div>
                    {subjects.isPending ? <Skeleton className="h-5 w-24" /> : (subjects.data ?? []).length === 0
                      ? <p className="text-xs text-ink-3">None assigned yet. An administrator assigns subjects to teachers.</p>
                      : (
                        <ul className="space-y-1 text-xs text-ink-2">
                          {(subjects.data ?? []).slice(0, 6).map((subject) => <li key={subject.id} className="truncate">{subject.name}{subject.code ? ` · ${subject.code}` : ''}</li>)}
                          {(subjects.data ?? []).length > 6 && <li className="text-ink-3">+{(subjects.data ?? []).length - 6} more</li>}
                        </ul>
                      )}
                  </Card>
                )}
              </div>
            </section>
          )}
        </div>
      )}

      <section className="mb-6">
        <h2 className="mb-3 text-sm font-semibold text-ink">Quick actions</h2>
        <div className="flex flex-wrap gap-2">
          {[
            has('ATTENDANCE_VIEW') && { to: '/attendance', label: 'Record attendance', icon: ClipboardCheck },
            has('SCORE_CREATE') && { to: '/grading', label: 'Enter scores', icon: FileSpreadsheet },
            has('ASSIGNMENT_CREATE') && { to: '/assignments', label: 'New assignment', icon: BookOpen },
            has('TIMETABLE_VIEW') && { to: '/my-schedule', label: 'My schedule', icon: CalendarClock },
            has('ANNOUNCEMENT_VIEW') && { to: '/communication/news', label: 'News', icon: Bell },
          ].filter(Boolean).map((action) => {
            const item = action as { to: string; label: string; icon: typeof Bell }
            return (
              <Link
                key={item.to}
                to={`/${slug}${item.to}` as never}
                className="inline-flex h-9 items-center gap-2 rounded-lg border border-line bg-surface px-3 text-xs font-medium text-ink hover:bg-surface-2"
              >
                <item.icon className="h-4 w-4 text-brand" aria-hidden />{item.label}
              </Link>
            )
          })}
        </div>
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
