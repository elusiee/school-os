import { useEffect, useMemo, useState } from 'react'
import { Link, useSearch } from '@tanstack/react-router'
import { ArrowLeft, Users } from 'lucide-react'
import { useAuth } from '@/stores/auth'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useSessionTerm } from '../options'
import { PersonalTimetables, SessionList } from './personal-components'
import { fullName } from '@/lib/format'
import { useGetMyChildrenCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import {
  useGetChildAssessments, useGetChildTimetable,
} from '@/lib/api/generated/endpoints/personal-schedule-controller/personal-schedule-controller'
import { Card, Skeleton } from '@/components/ui/primitives'
import { Segmented, Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

type Tab = 'timetable' | 'assessments'

/** Published schedules for one verified child. The child list itself lives on /children. */
export function ChildSchedulePage() {
  const slug = useAuth((s) => s.tenantSlug)!
  const { has } = usePermissions()
  const search = useSearch({ strict: false }) as { child?: string }
  const children = useGetMyChildrenCrossBranch({ query: { retry: false } })
  const st = useSessionTerm()
  const [studentId, setStudentId] = useState('')
  const [tab, setTab] = useState<Tab>('timetable')
  const canTimetable = has('TIMETABLE_VIEW')
  const canAssessments = has('ASSESSMENT_SCHEDULE_VIEW')
  const rows = children.data ?? []
  const child = useMemo(() => rows.find((c) => c.studentProfileId === studentId), [rows, studentId])
  const selectedTerm = st.terms.find((t) => t.id === st.termId)

  const tabs = [
    ...(canTimetable ? [{ value: 'timetable' as const, label: 'Timetable' }] : []),
    ...(canAssessments ? [{ value: 'assessments' as const, label: 'Assessments' }] : []),
  ]

  useEffect(() => {
    if (studentId) return
    const requested = rows.find((c) => c.studentProfileId === search.child)
    const initial = requested ?? rows[0]
    if (initial?.studentProfileId) setStudentId(initial.studentProfileId)
  }, [rows, search.child, studentId])

  useEffect(() => {
    if (tabs.length && !tabs.some((t) => t.value === tab)) setTab(tabs[0].value)
  }, [tabs, tab])

  const timetable = useGetChildTimetable(studentId, { termId: st.termId || undefined }, { query: { enabled: !!studentId && canTimetable && tab === 'timetable' } })
  const assessments = useGetChildAssessments(studentId, {
    from: selectedTerm?.startDate || undefined,
    to: selectedTerm?.endDate || undefined,
  }, { query: { enabled: !!studentId && canAssessments && tab === 'assessments' } })

  if (children.isError) return <><PageHeader title="Child schedule" /><ErrorState error={children.error} onRetry={() => children.refetch()} /></>

  return (
    <>
      <PageHeader
        title="Child schedule"
        description="Published timetable and assessment dates for one child linked to your account."
        actions={<Link to={`/${slug}/children` as never} className="inline-flex items-center gap-1 text-sm font-medium text-brand hover:underline"><ArrowLeft className="h-4 w-4" aria-hidden />My children</Link>}
      />

      {children.isPending ? <Skeleton className="h-40 w-full" />
        : rows.length === 0 ? <EmptyState title="No children linked" description="Ask the school office to link your account to your children. Once linked, their schedules appear here." />
          : (
            <>
              <Card className="mb-5 p-4">
                <div className="flex flex-wrap items-end gap-3">
                  <div className="min-w-[14rem] flex-1">
                    <label htmlFor="child-schedule-child" className="mb-1 block text-xs font-medium text-ink-2">Child</label>
                    <Select id="child-schedule-child" value={studentId} onChange={(e) => setStudentId(e.target.value)}>
                      {rows.map((c) => <option key={c.studentProfileId} value={c.studentProfileId}>{fullName(c)}{c.classSectionName ? ` · ${c.classSectionName}` : ''}</option>)}
                    </Select>
                  </div>
                  {child && (
                    <p className="flex items-center gap-2 pb-2 text-sm text-ink-2"><Users className="h-4 w-4 text-ink-3" aria-hidden />{child.admissionNumber ?? ''}{child.branchName ? ` · ${child.branchName}` : ''}{child.classSectionName ? ` · ${child.classSectionName}` : ''}</p>
                  )}
                  <div className="w-44">
                    <label htmlFor="child-schedule-session" className="mb-1 block text-xs font-medium text-ink-2">Session</label>
                    <Select id="child-schedule-session" value={st.sessionId} onChange={(e) => st.setSessionId(e.target.value)} disabled={st.loading}>
                      {st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
                    </Select>
                  </div>
                  <div className="w-44">
                    <label htmlFor="child-schedule-term" className="mb-1 block text-xs font-medium text-ink-2">Term</label>
                    <Select id="child-schedule-term" value={st.termId} onChange={(e) => st.setTermId(e.target.value)} placeholder={st.termOptions.length ? 'Choose a term' : 'No terms'} disabled={st.loading}>
                      {st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
                    </Select>
                  </div>
                </div>
                {st.error && <p className="mt-2 text-sm text-danger">Session and term options could not be loaded.</p>}
              </Card>

              <div className="mb-4"><Segmented value={tab} onChange={setTab} label="Child schedule view" options={tabs} /></div>

              {tab === 'timetable' && (
                timetable.isError ? <ErrorState error={timetable.error} onRetry={() => timetable.refetch()} />
                  : timetable.isPending ? <Skeleton className="h-72 w-full" />
                    : <PersonalTimetables items={timetable.data ?? []} emptyTitle="No published timetable" emptyDescription="Once the school publishes a timetable for this child's class, it appears here." />
              )}

              {tab === 'assessments' && (
                assessments.isError ? <ErrorState error={assessments.error} onRetry={() => assessments.refetch()} />
                  : assessments.isPending ? <Skeleton className="h-40 w-full" />
                    : <SessionList sessions={assessments.data?.sessions ?? []} emptyTitle="No assessment sessions" emptyDescription="Published examination dates, times and venues for this child appear here." />
              )}
            </>
          )}
    </>
  )
}
