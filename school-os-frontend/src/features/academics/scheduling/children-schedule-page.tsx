import { useEffect, useMemo, useState } from 'react'
import { Users } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useSessionTerm } from '../options'
import { PersonalTimetables, SessionList } from './personal-components'
import { fullName } from '@/lib/format'
import {
  useGetMyChildrenCrossBranch,
} from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import {
  useGetChildAssessments, useGetChildTimetable,
} from '@/lib/api/generated/endpoints/personal-schedule-controller/personal-schedule-controller'
import { Card, Skeleton } from '@/components/ui/primitives'
import { Segmented, Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

type Tab = 'timetable' | 'assessments'

export function ChildrenSchedulePage() {
  const { has } = usePermissions()
  const children = useGetMyChildrenCrossBranch()
  const st = useSessionTerm()
  const [studentId, setStudentId] = useState('')
  const [tab, setTab] = useState<Tab>('timetable')
  const canTimetable = has('TIMETABLE_VIEW')
  const canAssessments = has('ASSESSMENT_SCHEDULE_VIEW')
  const rows = children.data ?? []
  const child = useMemo(() => rows.find((c) => c.studentProfileId === studentId), [rows, studentId])

  useEffect(() => {
    if (!studentId && rows.length > 0) setStudentId(rows[0].studentProfileId ?? '')
  }, [studentId, rows])

  const timetable = useGetChildTimetable(studentId, { termId: st.termId || undefined }, { query: { enabled: !!studentId && canTimetable && tab === 'timetable' } })
  const assessments = useGetChildAssessments(studentId, {}, { query: { enabled: !!studentId && canAssessments && tab === 'assessments' } })

  const tabs = [
    ...(canTimetable ? [{ value: 'timetable' as const, label: 'Timetable' }] : []),
    ...(canAssessments ? [{ value: 'assessments' as const, label: 'Assessments' }] : []),
  ]

  if (children.isError) return <><PageHeader title="My children" /><ErrorState error={children.error} onRetry={() => children.refetch()} /></>

  return (
    <>
      <PageHeader title="My children" description="The published timetable and assessment schedule for each child linked to your account." />

      {children.isPending ? <Skeleton className="h-40 w-full" />
        : rows.length === 0 ? <EmptyState title="No children linked" description="Ask the school office to link your account to your children. Once linked, their schedules appear here." />
        : (
          <>
            <Card className="mb-5 p-4">
              <div className="flex flex-wrap items-end gap-3">
                <div className="min-w-[14rem] flex-1">
                  <label htmlFor="child-select" className="mb-1 block text-xs font-medium text-ink-2">Child</label>
                  <Select id="child-select" value={studentId} onChange={(e) => setStudentId(e.target.value)}>
                    {rows.map((c) => <option key={c.studentProfileId} value={c.studentProfileId}>{fullName(c)}{c.classSectionName ? ` · ${c.classSectionName}` : ''}</option>)}
                  </Select>
                </div>
                {child && (
                  <p className="flex items-center gap-2 pb-2 text-sm text-ink-2"><Users className="h-4 w-4 text-ink-3" aria-hidden />{child.admissionNumber ?? ''}{child.branchName ? ` · ${child.branchName}` : ''}{child.classSectionName ? ` · ${child.classSectionName}` : ''}</p>
                )}
                {tab === 'timetable' && (
                  <div className="w-44">
                    <label htmlFor="child-term" className="mb-1 block text-xs font-medium text-ink-2">Term</label>
                    <Select id="child-term" value={st.termId} onChange={(e) => st.setTermId(e.target.value)}>
                      {st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
                    </Select>
                  </div>
                )}
              </div>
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
