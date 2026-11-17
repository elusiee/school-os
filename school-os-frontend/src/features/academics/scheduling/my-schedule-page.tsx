import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useSessionTerm } from '../options'
import { PersonalTimetables, SessionList } from './personal-components'
import {
  useGetMyAssessments, useGetMyInvigilation, useGetMyTimetable,
} from '@/lib/api/generated/endpoints/personal-schedule-controller/personal-schedule-controller'
import { Skeleton } from '@/components/ui/primitives'
import { Segmented, Select } from '@/components/ui/controls'
import { ErrorState, PageHeader } from '@/components/ui/states'
import { useState } from 'react'

type Tab = 'timetable' | 'assessments' | 'invigilation'

export function MySchedulePage() {
  const { has } = usePermissions()
  const userId = useAuth((s) => s.user?.id)
  const st = useSessionTerm()
  const [tab, setTab] = useState<Tab>('timetable')
  const canTimetable = has('TIMETABLE_VIEW')
  const canAssessments = has('ASSESSMENT_SCHEDULE_VIEW')

  const timetable = useGetMyTimetable({ termId: st.termId || undefined }, { query: { enabled: canTimetable && tab === 'timetable' } })
  const assessments = useGetMyAssessments({ termId: st.termId || undefined }, { query: { enabled: canAssessments && tab === 'assessments' } })
  const invigilation = useGetMyInvigilation({}, { query: { enabled: canAssessments && tab === 'invigilation' } })

  const tabs = [
    ...(canTimetable ? [{ value: 'timetable' as const, label: 'My timetable' }] : []),
    ...(canAssessments ? [{ value: 'assessments' as const, label: 'My assessments' }, { value: 'invigilation' as const, label: 'Invigilation' }] : []),
  ]

  const showTerm = tab === 'timetable' || tab === 'assessments'

  return (
    <>
      <PageHeader title="My schedule" description="Your teaching timetable, the assessment sessions that concern you, and any invigilation you have been assigned." />

      <div className="mb-5 flex flex-wrap items-end justify-between gap-3">
        <Segmented value={tab} onChange={setTab} label="Schedule view" options={tabs} />
        {showTerm && (
          <div className="w-48">
            <label htmlFor="my-term" className="mb-1 block text-xs font-medium text-ink-2">Term</label>
            <Select id="my-term" value={st.termId} onChange={(e) => st.setTermId(e.target.value)}>
              {st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
            </Select>
          </div>
        )}
      </div>

      {tab === 'timetable' && (
        timetable.isError ? <ErrorState error={timetable.error} onRetry={() => timetable.refetch()} />
          : timetable.isPending ? <Skeleton className="h-72 w-full" />
          : <PersonalTimetables items={timetable.data ?? []} emptyTitle="No teaching timetable" emptyDescription="Once a timetable with your lessons is published, it appears here." />
      )}

      {tab === 'assessments' && (
        assessments.isError ? <ErrorState error={assessments.error} onRetry={() => assessments.refetch()} />
          : assessments.isPending ? <Skeleton className="h-40 w-full" />
          : <SessionList sessions={assessments.data ?? []} userId={userId} emptyTitle="No assessment sessions" emptyDescription="Sessions for subjects you teach, or sessions for your classes, appear here after publication." />
      )}

      {tab === 'invigilation' && (
        invigilation.isError ? <ErrorState error={invigilation.error} onRetry={() => invigilation.refetch()} />
          : invigilation.isPending ? <Skeleton className="h-40 w-full" />
          : <SessionList sessions={invigilation.data ?? []} userId={userId} showRole emptyTitle="No invigilation assigned" emptyDescription="When you are assigned as an invigilator on a published assessment, it appears here." />
      )}
    </>
  )
}
