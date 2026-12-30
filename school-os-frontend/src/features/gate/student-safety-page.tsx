import { useEffect, useState } from 'react'
import { useDebounced } from '@/hooks/use-debounced'
import { useSectionOptions } from '@/features/academics/options'
import { useBranches } from '@/app/workspace'
import { useGetGateDashboard, useListGateCampus, useGetLateArrivals, useGetGateActivity, useGetGatePickupReport, useGetGateDismissalPolicy, useGetStudentDismissalAuthorization, useUpdateStudentDismissalAuthorization, useSuspendStudentDismissal, useReinstateStudentDismissal } from '@/lib/api/gate'
import type { DismissalTimeWindow, GateActivityResponse, GateCampusEntryResponse, GateEventResponse, PickupReleaseReportRow, SchoolDismissalAuthorizationUpdateRequest } from '@/lib/api/gate'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Select, Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { fullName } from '@/lib/format'
import { StudentPicker } from '@/features/shared/student-picker'
import { Button } from '@/components/ui/button'
import { DismissalEvaluation, DismissalHistory, DismissalWindowsEditor, dismissalWindowsError } from './dismissal-controls'

type SafetyTab = 'campus' | 'late' | 'activity' | 'pickups' | 'dismissal'

/**
 * Class-teacher facing safety workspace. Read-only by design: recording gate movements and
 * releasing students stays in the Gate module, which is staffed by the gateman.
 * Every row comes from the existing gate endpoints; no separate safety records are invented.
 */
export function StudentSafetyPage() {
  const { has } = usePermissions()
  const { active } = useBranches()
  const branchId = active?.id ?? ''
  const canViewClassSections = has('CLASS_VIEW')
  const sections = useSectionOptions(canViewClassSections)
  const [tab, setTab] = useState<SafetyTab>('campus')
  const [classSectionId, setClassSectionId] = useState('')
  const [search, setSearch] = useState('')
  const [activityPage, setActivityPage] = useState(0)
  const [pickupPage, setPickupPage] = useState(0)
  const [dismissalStudentId, setDismissalStudentId] = useState('')
  const [schoolStatus, setSchoolStatus] = useState<SchoolDismissalAuthorizationUpdateRequest['status']>('DISABLED')
  const [schoolStartDate, setSchoolStartDate] = useState('')
  const [schoolEndDate, setSchoolEndDate] = useState('')
  const [schoolWindows, setSchoolWindows] = useState<DismissalTimeWindow[]>([])
  const [schoolReason, setSchoolReason] = useState('')
  const [schoolActionError, setSchoolActionError] = useState('')
  const [schoolActionSuccess, setSchoolActionSuccess] = useState('')
  const [suspensionReason, setSuspensionReason] = useState('')
  const [suspensionThrough, setSuspensionThrough] = useState('')
  const [reinstatementReason, setReinstatementReason] = useState('')
  const [suspensionError, setSuspensionError] = useState('')
  const [suspensionSuccess, setSuspensionSuccess] = useState('')
  const searchDebounced = useDebounced(search)

  const canCampus = has('GATE_CAMPUS_VIEW')
  const canHistory = has('GATE_HISTORY_VIEW')
  const canReports = has('GATE_REPORT_VIEW')
  const canManageDismissal = has('GATE_STUDENT_DISMISSAL_MANAGE')
  const canManagePolicy = has('GATE_SETTINGS_MANAGE')

  const dashboard = useGetGateDashboard(undefined, undefined, canCampus)
  const campus = useListGateCampus({ page: 0, size: 20, search: searchDebounced.trim() || undefined, classSectionId: classSectionId || undefined }, canCampus)
  const late = useGetLateArrivals(undefined, undefined, canHistory)
  const activity = useGetGateActivity({ page: activityPage, size: 20, search: searchDebounced.trim() || undefined, classSectionId: classSectionId || undefined }, canHistory)
  const pickups = useGetGatePickupReport({ page: pickupPage, size: 20, search: searchDebounced.trim() || undefined, classSectionId: classSectionId || undefined }, canReports)
  const dismissalPolicy = useGetGateDismissalPolicy(branchId, canManagePolicy && tab === 'dismissal')
  const studentDismissal = useGetStudentDismissalAuthorization(dismissalStudentId, canManageDismissal)
  const updateSchoolDecision = useUpdateStudentDismissalAuthorization(dismissalStudentId)
  const suspendDismissal = useSuspendStudentDismissal(dismissalStudentId)
  const reinstateDismissal = useReinstateStudentDismissal(dismissalStudentId)
  const dismissalState = studentDismissal.data
  const schoolWindowError = schoolStatus === 'ENABLED'
    ? dismissalWindowsError(schoolWindows, true)
    : ''
  const schoolDateError = schoolStartDate && schoolEndDate && schoolEndDate < schoolStartDate
    ? 'The end date must be on or after the start date.'
    : ''

  const tabs: { value: SafetyTab; label: string }[] = [
    ...(canCampus ? [{ value: 'campus' as SafetyTab, label: 'On campus now' }] : []),
    ...(canHistory ? [{ value: 'late' as SafetyTab, label: 'Late arrivals' }, { value: 'activity' as SafetyTab, label: 'Movement timeline' }] : []),
    ...(canReports ? [{ value: 'pickups' as SafetyTab, label: 'Pickup releases' }] : []),
  ]
  const current = tabs.some((t) => t.value === tab) ? tab : (tabs[0]?.value ?? 'campus')

  useEffect(() => {
    const decision = dismissalState?.schoolDecision
    setSchoolStatus(decision?.status === 'ENABLED' || decision?.status === 'REVOKED' ? decision.status : 'DISABLED')
    setSchoolStartDate(decision?.effectiveStartDate ?? '')
    setSchoolEndDate(decision?.effectiveEndDate ?? '')
    setSchoolWindows((decision?.windows ?? []).map((window) => ({
      ...window,
      startTime: window.startTime.slice(0, 5),
      endTime: window.endTime.slice(0, 5),
    })))
    setSchoolReason('')
    setSchoolActionError('')
    setSchoolActionSuccess('')
    setSuspensionReason('')
    setSuspensionThrough('')
    setReinstatementReason('')
    setSuspensionError('')
    setSuspensionSuccess('')
  }, [dismissalStudentId, dismissalState])

  const saveSchoolDecision = async () => {
    if (!dismissalStudentId) return
    setSchoolActionError('')
    setSchoolActionSuccess('')
    try {
      await updateSchoolDecision.mutateAsync({
        status: schoolStatus,
        ...(schoolStartDate ? { effectiveStartDate: schoolStartDate } : {}),
        ...(schoolEndDate ? { effectiveEndDate: schoolEndDate } : {}),
        windows: schoolStatus === 'ENABLED' ? schoolWindows : [],
        reason: schoolReason.trim(),
      })
      setSchoolActionSuccess('School dismissal decision saved.')
    } catch {
      setSchoolActionError('School dismissal decision could not be saved. Check branch policy and authorization, then retry.')
    }
  }

  const submitSuspension = async () => {
    if (!dismissalStudentId || !suspensionReason.trim()) return
    setSuspensionError('')
    setSuspensionSuccess('')
    try {
      await suspendDismissal.mutateAsync({
        reason: suspensionReason.trim(),
        ...(suspensionThrough ? { suspendedThrough: suspensionThrough } : {}),
      })
      setSuspensionSuccess('Independent dismissal suspended.')
    } catch {
      setSuspensionError('Dismissal could not be suspended. Refresh the student record and retry.')
    }
  }

  const submitReinstatement = async () => {
    if (!dismissalStudentId || !reinstatementReason.trim()) return
    setSuspensionError('')
    setSuspensionSuccess('')
    try {
      await reinstateDismissal.mutateAsync({ reason: reinstatementReason.trim() })
      setSuspensionSuccess('Independent dismissal reinstated.')
    } catch {
      setSuspensionError('Dismissal could not be reinstated. Check the suspension status and retry.')
    }
  }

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
      {current === 'dismissal' && canManageDismissal && (
        <div className="mt-4 space-y-4">
          <Card className="p-5">
            <h2 className="font-semibold text-ink">Manage an individual student's self-dismissal</h2>
            <p className="mt-1 text-sm text-ink-2">Search the existing student directory to manage any student in your resource scope, whether on campus or not. The server checks authorization for each selected student.</p>
            <div className="mt-4 max-w-xl">
              <Field id="dismissal-management-student" label="Student">
                {(aria) => <StudentPicker id={aria.id} value={dismissalStudentId} onChange={(id) => setDismissalStudentId(id)} />}
              </Field>
            </div>
          </Card>
          {!dismissalStudentId ? <EmptyState title="Choose a student" description="Search by name or admission number. Student dismissal permission is not created by selecting a student." />
            : studentDismissal.isError ? <ErrorState error={studentDismissal.error} onRetry={() => studentDismissal.refetch()} />
              : studentDismissal.isPending || !dismissalState ? <Skeleton className="h-52 w-full" />
                : <>
                  <Card className="space-y-4 p-5">
                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div>
                        <h3 className="text-lg font-semibold text-ink">{dismissalState.studentName}</h3>
                        <p className="text-sm text-ink-2">{dismissalState.admissionNumber} · {dismissalState.className}{dismissalState.classSectionName ? ` · ${dismissalState.classSectionName}` : ''}</p>
                        <p className="text-sm text-ink-2">{dismissalState.branchName}</p>
                      </div>
                      <Badge tone={dismissalState.suspension?.status === 'SUSPENDED' ? 'danger' : 'neutral'}>
                        {dismissalState.suspension?.status === 'SUSPENDED' ? 'Suspended' : 'Not suspended'}
                      </Badge>
                    </div>
                    <div className="grid gap-3 sm:grid-cols-2">
                      <div className="rounded-lg border border-line p-3">
                        <p className="text-xs text-ink-3">Parent consent</p>
                        <p className="mt-1 text-sm text-ink">{dismissalState.parentDecision?.status ?? 'No parent decision'}</p>
                        {dismissalState.parentDecision?.reason && <p className="mt-1 text-xs text-ink-3">{dismissalState.parentDecision.reason}</p>}
                      </div>
                      <div className="rounded-lg border border-line p-3">
                        <p className="text-xs text-ink-3">School decision</p>
                        <p className="mt-1 text-sm text-ink">{dismissalState.schoolDecision?.status ?? 'No school decision'}</p>
                        {dismissalState.schoolDecision?.reason && <p className="mt-1 text-xs text-ink-3">{dismissalState.schoolDecision.reason}</p>}
                      </div>
                    </div>
                    <DismissalEvaluation decision={dismissalState.effectiveDecision} />
                    <p className="text-xs text-ink-3">
                      {dismissalPolicy.data
                        ? `Branch timezone: ${dismissalPolicy.data.timeZone} · Pickup verification ${dismissalPolicy.data.pickupVerificationRequired ? 'required' : 'not required'}`
                        : 'Decision dates and windows use the student’s branch timezone.'}
                    </p>
                    {dismissalPolicy.data && !dismissalPolicy.data.pickupVerificationRequired && !dismissalPolicy.data.selfDismissalEnabled && <p className="text-xs text-ink-2">
                      The branch permits standard active-card scan plus authenticated staff confirmation only when this student has no individual dismissal authorization or restriction. This is not a self-dismissal grant; any student-specific record is strictly evaluated.
                    </p>}
                    {dismissalPolicy.isError && canManagePolicy && <p role="status" className="text-xs text-warn">Branch timezone and management policy could not be loaded.</p>}
                  </Card>

                  <Card className="space-y-4 p-5">
                    <div>
                      <h3 className="font-semibold text-ink">School approval or disable</h3>
                      <p className="mt-1 text-sm text-ink-2">Saving an approval is a separate per-student action. It does not enable any other student.</p>
                    </div>
                    {dismissalPolicy.data && !dismissalPolicy.data.schoolManagementEnabled && schoolStatus === 'ENABLED' && <p role="status" className="text-sm text-warn">School-issued approvals are disabled by branch policy. Change the status to disabled to remove an existing approval.</p>}
                    <div className="grid gap-3 sm:grid-cols-2">
                      <Field id="school-dismissal-status" label="School decision">
                        {(aria) => <Select {...aria} value={schoolStatus} onChange={(event) => {
                          setSchoolStatus(event.target.value as SchoolDismissalAuthorizationUpdateRequest['status'])
                          setSchoolActionError('')
                        }}>
                          <option value="ENABLED">Approve</option>
                          <option value="DISABLED">Disable</option>
                          <option value="REVOKED">Revoke</option>
                        </Select>}
                      </Field>
                      <Field id="school-dismissal-reason" label="Reason (required)">
                        {(aria) => <Textarea {...aria} maxLength={2000} value={schoolReason} onChange={(event) => setSchoolReason(event.target.value)} />}
                      </Field>
                    </div>
                    <div className="grid gap-3 sm:grid-cols-2">
                      <Field id="school-dismissal-start-date" label="Effective from (optional)">
                        {(aria) => <Input {...aria} type="date" value={schoolStartDate} onChange={(event) => setSchoolStartDate(event.target.value)} />}
                      </Field>
                      <Field id="school-dismissal-end-date" label="Effective through (optional)">
                        {(aria) => <Input {...aria} type="date" value={schoolEndDate} onChange={(event) => setSchoolEndDate(event.target.value)} />}
                      </Field>
                    </div>
                    <DismissalWindowsEditor
                      idPrefix="school-dismissal-window"
                      windows={schoolWindows}
                      disabled={schoolStatus !== 'ENABLED'}
                      onChange={setSchoolWindows}
                    />
                    {schoolDateError && <p role="alert" className="text-sm text-danger">{schoolDateError}</p>}
                    {schoolWindowError && <p role="alert" className="text-sm text-danger">{schoolWindowError}</p>}
                    {schoolActionError && <p role="alert" className="text-sm text-danger">{schoolActionError}</p>}
                    {schoolActionSuccess && <p role="status" className="text-sm text-ink">{schoolActionSuccess}</p>}
                    <Button
                      loading={updateSchoolDecision.isPending}
                      disabled={!schoolReason.trim() || !!schoolWindowError || !!schoolDateError || (schoolStatus === 'ENABLED' && dismissalPolicy.data?.schoolManagementEnabled === false)}
                      onClick={() => void saveSchoolDecision()}
                    >Save school decision</Button>
                  </Card>

                  <Card className="space-y-4 p-5">
                    <div>
                      <h3 className="font-semibold text-ink">Temporary suspension</h3>
                      <p className="mt-1 text-sm text-ink-2">Suspension immediately overrides parent consent and school approval until reinstated or its end date.</p>
                      {dismissalState.suspension?.status === 'SUSPENDED' && <p className="mt-2 text-sm text-warn">
                        Suspended{dismissalState.suspension.suspendedThrough ? ` through ${dismissalState.suspension.suspendedThrough}` : ' indefinitely'}: {dismissalState.suspension.reason}
                      </p>}
                    </div>
                    {dismissalState.suspension?.status === 'SUSPENDED' ? (
                      <div className="space-y-3">
                        <Field id="dismissal-reinstatement-reason" label="Reinstatement reason (required)">
                          {(aria) => <Textarea {...aria} maxLength={2000} value={reinstatementReason} onChange={(event) => setReinstatementReason(event.target.value)} />}
                        </Field>
                        <Button variant="secondary" loading={reinstateDismissal.isPending} disabled={!reinstatementReason.trim()} onClick={() => void submitReinstatement()}>Reinstate dismissal</Button>
                      </div>
                    ) : (
                      <div className="space-y-3">
                        <Field id="dismissal-suspension-reason" label="Suspension reason (required)">
                          {(aria) => <Textarea {...aria} maxLength={2000} value={suspensionReason} onChange={(event) => setSuspensionReason(event.target.value)} />}
                        </Field>
                        <Field id="dismissal-suspension-through" label="Suspend through (optional)">
                          {(aria) => <Input {...aria} type="date" value={suspensionThrough} onChange={(event) => setSuspensionThrough(event.target.value)} />}
                        </Field>
                        <Button variant="secondary" loading={suspendDismissal.isPending} disabled={!suspensionReason.trim()} onClick={() => void submitSuspension()}>Suspend independent dismissal</Button>
                      </div>
                    )}
                    {suspensionError && <p role="alert" className="text-sm text-danger">{suspensionError}</p>}
                    {suspensionSuccess && <p role="status" className="text-sm text-ink">{suspensionSuccess}</p>}
                  </Card>

                  <Card className="space-y-3 p-5">
                    <h3 className="font-semibold text-ink">Dismissal audit history</h3>
                    <DismissalHistory history={dismissalState.history} timeZone={dismissalPolicy.data?.timeZone} />
                  </Card>
                </>}
        </div>
      )}
    </>
  )
}
