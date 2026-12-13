import { useState } from 'react'
import { useDebounced } from '@/hooks/use-debounced'
import { useSectionOptions } from '@/features/academics/options'
import { useGetGateDashboard, useListGateCampus, useGetLateArrivals, useGetGateActivity, useGetGatePickupReport } from '@/lib/api/gate'
import type { GateActivityResponse, GateCampusEntryResponse, GateEventResponse, PickupReleaseReportRow } from '@/lib/api/gate'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Select, Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { fullName } from '@/lib/format'

type SafetyTab = 'campus' | 'late' | 'activity' | 'pickups'

/**
 * Class-teacher facing safety workspace. Read-only by design: recording gate movements and
 * releasing students stays in the Gate module, which is staffed by the gateman.
 * Every row comes from the existing gate endpoints; no separate safety records are invented.
 */
export function StudentSafetyPage() {
  const { has } = usePermissions()
  const canViewClassSections = has('CLASS_VIEW')
  const sections = useSectionOptions(canViewClassSections)
  const [tab, setTab] = useState<SafetyTab>('campus')
  const [classSectionId, setClassSectionId] = useState('')
  const [search, setSearch] = useState('')
  const [activityPage, setActivityPage] = useState(0)
  const [pickupPage, setPickupPage] = useState(0)
  const searchDebounced = useDebounced(search)

  const canCampus = has('GATE_CAMPUS_VIEW')
  const canHistory = has('GATE_HISTORY_VIEW')
  const canReports = has('GATE_REPORT_VIEW')

  const dashboard = useGetGateDashboard(undefined, undefined, canCampus)
  const campus = useListGateCampus({ page: 0, size: 20, search: searchDebounced.trim() || undefined, classSectionId: classSectionId || undefined }, canCampus)
  const late = useGetLateArrivals(undefined, undefined, canHistory)
  const activity = useGetGateActivity({ page: activityPage, size: 20, search: searchDebounced.trim() || undefined, classSectionId: classSectionId || undefined }, canHistory)
  const pickups = useGetGatePickupReport({ page: pickupPage, size: 20, search: searchDebounced.trim() || undefined, classSectionId: classSectionId || undefined }, canReports)

  const tabs: { value: SafetyTab; label: string }[] = [
    ...(canCampus ? [{ value: 'campus' as SafetyTab, label: 'On campus now' }] : []),
    ...(canHistory ? [{ value: 'late' as SafetyTab, label: 'Late arrivals' }, { value: 'activity' as SafetyTab, label: 'Movement timeline' }] : []),
    ...(canReports ? [{ value: 'pickups' as SafetyTab, label: 'Pickup releases' }] : []),
  ]
  const current = tabs.some((t) => t.value === tab) ? tab : (tabs[0]?.value ?? 'campus')

  const campusColumns: Column<GateCampusEntryResponse>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div>) },
    { header: 'Class', cell: (r) => r.classSectionName ?? '-' },
    { header: 'Arrived', cell: (r) => r.eventTime ?? '-' },
  ]
  const lateColumns: Column<GateEventResponse>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div>) },
    { header: 'Time', cell: (r) => r.eventTime ?? '-' },
    { header: 'Status', cell: () => <Badge tone="warn">Late</Badge> },
  ]
  const activityColumns: Column<GateActivityResponse>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div>) },
    { header: 'Event', cell: (r) => r.eventType ?? '-' },
    { header: 'Class', cell: (r) => r.classSectionName ?? '-' },
    { header: 'Time', cell: (r) => r.eventTime ?? '-' },
    { header: 'Status', cell: (r) => r.classification ? <Badge tone={r.classification === 'LATE' ? 'warn' : 'ok'}>{r.classification}</Badge> : '-' },
  ]
  const pickupColumns: Column<PickupReleaseReportRow>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div>) },
    { header: 'Class', cell: (r) => r.classSectionName ?? '-' },
    { header: 'Released to', cell: (r) => r.collectorName ?? '-' },
    { header: 'Type', cell: (r) => <Badge tone={r.releaseType === 'EXCEPTIONAL_RELEASE' ? 'warn' : 'ok'}>{r.releaseType === 'EXCEPTIONAL_RELEASE' ? 'Exceptional' : 'Verified pickup'}</Badge> },
    { header: 'Time', cell: (r) => r.releaseTime ?? '-' },
  ]

  if (tabs.length === 0) {
    return <><PageHeader title="Student safety" description="Read-only presence and movement information for your classes." /><EmptyState title="No access" description="Ask your administrator for on-campus or gate-history access to view student safety information." /></>
  }

  return (
    <>
      <PageHeader title="Student safety" description="Read-only presence and movement information for the students in your care. Recording movements and releasing students is handled in Gate." />
      {canCampus && dashboard.data && (
        <div className="mb-5 grid gap-3 sm:grid-cols-3">
          <Card className="p-4"><p className="text-xs text-ink-3">On site now</p><p className="mt-1 text-xl font-semibold text-ink">{dashboard.data.currentlyOnCampus}</p></Card>
          <Card className="p-4"><p className="text-xs text-ink-3">Late arrivals</p><p className="mt-1 text-xl font-semibold text-ink">{dashboard.data.lateArrivals}</p></Card>
          <Card className="p-4"><p className="text-xs text-ink-3">Not yet in</p><p className="mt-1 text-xl font-semibold text-ink">{dashboard.data.notYetArrived}</p></Card>
        </div>
      )}
      <div className="mb-4 grid gap-3 sm:grid-cols-2">
        <Field id="safety-search" label="Search student">{(a) => <Input {...a} value={search} onChange={(e) => { setSearch(e.target.value); setActivityPage(0); setPickupPage(0) }} placeholder="Name or admission number" />}</Field>
        {canViewClassSections && <Field id="safety-class" label="Class / section">{(a) => <Select {...a} value={classSectionId} onChange={(e) => { setClassSectionId(e.target.value); setActivityPage(0); setPickupPage(0) }} placeholder="All classes">{sections.options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>}
      </div>
      <Tabs label="Student safety sections" value={current} onChange={setTab} tabs={tabs} />
      {current === 'campus' && (campus.isError ? <ErrorState error={campus.error} onRetry={() => campus.refetch()} /> : campus.data?.length ? <DataTable columns={campusColumns} rows={campus.data} rowKey={(r) => r.studentProfileId ?? ''} /> : <EmptyState title="No students on campus" description="No on-campus records match the selected filters." />)}
      {current === 'late' && (late.isError ? <ErrorState error={late.error} onRetry={() => late.refetch()} /> : late.data?.length ? <DataTable columns={lateColumns} rows={late.data} rowKey={(r) => r.id ?? r.eventTime ?? ''} /> : <EmptyState title="No late arrivals" description="No late arrivals were recorded for this campus." />)}
      {current === 'activity' && (activity.isError ? <ErrorState error={activity.error} onRetry={() => activity.refetch()} /> : activity.data?.content?.length ? <><DataTable columns={activityColumns} rows={activity.data.content} rowKey={(r) => r.id ?? ''} /><Pagination page={activityPage} meta={activity.data.page} size={20} onPage={setActivityPage} /></> : <EmptyState title="No movements" description="No gate movements match the selected filters." />)}
      {current === 'pickups' && (pickups.isError ? <ErrorState error={pickups.error} onRetry={() => pickups.refetch()} /> : pickups.data?.content?.length ? <><DataTable columns={pickupColumns} rows={pickups.data.content} rowKey={(r) => r.releaseId ?? ''} /><Pagination page={pickupPage} meta={pickups.data.page} size={20} onPage={setPickupPage} /></> : <EmptyState title="No pickup releases" description="No pickup releases match the selected filters." />)}
    </>
  )
}
