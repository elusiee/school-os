import { useEffect, useMemo, useRef, useState } from 'react'
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query'
import { Download } from 'lucide-react'
import { useSectionOptions } from '@/features/academics/options'
import { RowMenu, useRun } from '@/features/shared/actions'
import { StudentPicker } from '@/features/shared/student-picker'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { useAuth } from '@/stores/auth'
import { listAttendanceSubjectAllocations, resolveAttendanceStudentCard } from '@/lib/api/attendance'
import { downloadFile } from '@/lib/download'
import { fullName } from '@/lib/format'
import { useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { useGetMyChildrenCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import { useDeleteAttendance, useGetMissedAttendanceRecords, useGetStudentSummary, useRecordDailyBatch, useRecordSubjectBatch, useReportAttendance, useUpdateAttendance } from '@/lib/api/generated/endpoints/attendance-controller/attendance-controller'
import type { AttendanceEntryStatus, AttendanceLine, MissedAttendanceResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Combobox, Segmented, Select, Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { cn } from '@/lib/utils'
import { HidScanInput } from '@/lib/scanning/hid-scan-input'
import { ScanCoordinator } from '@/lib/scanning/scan-coordinator'
import { dailyAttendanceSections, visibleSubjectAllocations } from './attendance-access'

type Status = 'PRESENT' | 'ABSENT' | 'LATE' | 'EXCUSED'
const STATUSES: { value: Status; label: string; tone: 'ok' | 'danger' | 'warn' | 'neutral'; on: string }[] = [
  { value: 'PRESENT', label: 'Present', tone: 'ok', on: 'bg-ok text-white border-ok' },
  { value: 'ABSENT', label: 'Absent', tone: 'danger', on: 'bg-danger text-white border-danger' },
  { value: 'LATE', label: 'Late', tone: 'warn', on: 'bg-warn text-white border-warn' },
  { value: 'EXCUSED', label: 'Excused', tone: 'neutral', on: 'bg-ink-2 text-white border-ink-2' },
]
const statusMeta = (s?: string) => STATUSES.find((x) => x.value === s)
/** Every attendance query (reports, missed list, per-student summaries) starts with this path, so one call refreshes them all. */
function useRefreshAttendance() {
  const qc = useQueryClient()
  return () => qc.invalidateQueries({ predicate: (q) => typeof q.queryKey[0] === 'string' && (q.queryKey[0] as string).startsWith('/attendance') })
}
const toDay = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const today = () => toDay(new Date())
const daysAgo = (n: number) => { const d = new Date(); d.setDate(d.getDate() - n); return toDay(d) }

/* ------------------------------------------------------------------ Mark */
function MarkTab() {
  const run = useRun(), refresh = useRefreshAttendance()
  const { has, hasAny, hasSchoolWide } = usePermissions()
  const userId = useAuth((state) => state.user?.id)
  const scanCoordinator = useMemo(() => new ScanCoordinator({ suffix: 'enter' }), [])
  const sections = useSectionOptions()
  const subjectAllocationsQuery = useQuery({
    queryKey: ['/attendance/subject-allocations'],
    queryFn: listAttendanceSubjectAllocations,
    enabled: has('ATTENDANCE_MARK'),
  })
  const organizationWideAttendance = hasSchoolWide('ATTENDANCE_MARK')
  const appointedSections = dailyAttendanceSections(sections.sections, userId, organizationWideAttendance)
  const subjectAllocations = visibleSubjectAllocations(
    subjectAllocationsQuery.data ?? [], userId, organizationWideAttendance,
  )
  const dailySectionIds = useMemo(() => new Set(appointedSections.map((section) => section.id)), [appointedSections])
  const dailyOptions = sections.options.filter((option) => dailySectionIds.has(option.value))
  const subjectSectionOptions = useMemo(() => [...new Map(subjectAllocations.map((allocation) => [
    allocation.classSectionId,
    { value: allocation.classSectionId, label: allocation.classSectionName },
  ])).values()], [subjectAllocations])
  const [sectionId, setSectionId] = useState('')
  const [date, setDate] = useState(today())
  const [mode, setMode] = useState<'daily' | 'subject'>('daily')
  const [subjectId, setSubjectId] = useState('')
  const modeOptions = useMemo(() => [
    ...(sections.loading || sections.error || dailyOptions.length > 0
      ? [{ value: 'daily' as const, label: 'Daily' }] : []),
    ...(subjectAllocationsQuery.isPending || subjectAllocationsQuery.isError || subjectSectionOptions.length > 0
      ? [{ value: 'subject' as const, label: 'By subject' }] : []),
  ], [sections.error, sections.loading, dailyOptions.length, subjectAllocationsQuery.isError,
    subjectAllocationsQuery.isPending, subjectSectionOptions.length])
  const currentSectionOptions = mode === 'daily' ? dailyOptions : subjectSectionOptions
  const sectionAllowed = currentSectionOptions.some((option) => option.value === sectionId)
  const subjects = subjectAllocations.filter((allocation) => allocation.classSectionId === sectionId)
  const canViewAttendance = hasAny(['ATTENDANCE_VIEW', 'ATTENDANCE_REPORT'])
  const roster = useLoadDirectory(
    { criteria: { classSectionId: sectionId, enrollmentStatus: 'ACTIVE' }, page: 0, size: 300 },
    { query: { enabled: !!sectionId && sectionAllowed && has('ATTENDANCE_MARK') } },
  )
  const students = useMemo(() => [...(roster.data?.content ?? [])].filter((s) => s.id).sort((a, b) => (a.lastName ?? '').localeCompare(b.lastName ?? '')), [roster.data])
  // What is already recorded for that day, so reopening a register shows what was saved.
  const existing = useReportAttendance({ from: date, to: date }, { query: { enabled: !!sectionId && sectionAllowed && canViewAttendance, retry: false } })
  const [marks, setMarks] = useState<Record<string, Status>>({})
  const [scannedStudentId, setScannedStudentId] = useState('')
  const [scanError, setScanError] = useState('')
  const [savedKey, setSavedKey] = useState('')
  const daily = useRecordDailyBatch(), bySubject = useRecordSubjectBatch()

  useEffect(() => { setSubjectId('') }, [sectionId, mode])
  useEffect(() => {
    if (sectionId && !sectionAllowed) setSectionId('')
  }, [sectionAllowed, sectionId])
  useEffect(() => {
    if (!modeOptions.some((option) => option.value === mode) && modeOptions[0]) setMode(modeOptions[0].value)
  }, [mode, modeOptions])
  const ready = !!sectionId && sectionAllowed && !roster.isPending
    && (!canViewAttendance || !existing.isPending)
  const key = `${sectionId}|${date}|${mode}|${subjectId}`
  const scanContextRef = useRef(key)
  scanContextRef.current = key
  useEffect(() => {
    scanCoordinator.reset()
    setScannedStudentId('')
    setScanError('')
  }, [key, scanCoordinator])
  useEffect(() => () => scanCoordinator.dispose(), [scanCoordinator])
  useEffect(() => {
    if (!ready) return
    const prior = new Map<string, Status>()
    for (const r of existing.data?.records ?? []) {
      if (r.studentId && (mode === 'daily' ? !r.subjectId : r.subjectId === subjectId) && r.date === date) {
        prior.set(r.studentId, r.status as Status)
      }
    }
    setMarks(Object.fromEntries(students.map((s) => [s.id!, prior.get(s.id!) ?? 'PRESENT'])))
    setSavedKey(prior.size ? key : '')
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ready, key, students, existing.data])

  const counts = STATUSES.map((s) => ({ ...s, n: Object.values(marks).filter((m) => m === s.value).length }))
  const canSave = students.length > 0 && !!date && sectionAllowed
    && (mode === 'daily' || subjects.some((subject) => subject.subjectId === subjectId))
  const save = async () => {
    const records = students.map((s) => ({ studentProfileId: s.id!, status: marks[s.id!] as AttendanceEntryStatus }))
    const ok = await run(async () => {
      if (mode === 'daily') await daily.mutateAsync({ data: { classSectionId: sectionId, date, records } })
      else await bySubject.mutateAsync({ data: { classSectionId: sectionId, subjectId, date, records } })
      await refresh()
    }, 'Attendance saved.')
    if (ok) setSavedKey(key)
  }

  const resolveAttendanceCard = async (payload: string, signal?: AbortSignal) => {
    const token = payload.trim().replace(/^SCHOOL-OS-ID:/, '')
    if (!/^[A-Za-z0-9_-]{40,64}$/.test(token) || !sectionId || !sectionAllowed) {
      setScanError('This is not a valid student ID card or no authorized class register is selected.')
      throw new Error('Invalid or unavailable scan')
    }
    const context = key
    try {
      const result = await resolveAttendanceStudentCard({
        token,
        classSectionId: sectionId,
        ...(mode === 'subject' && subjectId ? { subjectId } : {}),
      })
      if (signal?.aborted || scanContextRef.current !== context) return
      if (!students.some((student) => student.id === result.studentProfileId)) {
        setScanError('This student is not on the selected active class roster.')
        return
      }
      setScannedStudentId(result.studentProfileId)
      setScanError('')
    } catch {
      if (!signal?.aborted && scanContextRef.current === context) {
        setScanError('The student ID card could not be verified for this register. Try again.')
      }
      throw new Error('Attendance card validation failed')
    }
  }

  if (modeOptions.length === 0) {
    return <EmptyState title="No attendance classes assigned" description="Daily registers require an active Class Teacher appointment; subject registers require a subject allocation." />
  }
  const accessError = mode === 'daily' ? sections.error : subjectAllocationsQuery.error

  return (
    <>
      <Card className="mb-5 grid gap-4 p-4 sm:grid-cols-2 lg:grid-cols-4">
        <Field id="at-section" label="Class section" required>{(a) => <Combobox id={a.id} value={sectionId} onChange={setSectionId} options={currentSectionOptions} loading={mode === 'daily' ? sections.loading : subjectAllocationsQuery.isPending} placeholder="Choose a section" emptyText="No authorized class sections" />}</Field>
        <Field id="at-date" label="Date" required>{(a) => <Input {...a} type="date" max={today()} value={date} onChange={(e) => setDate(e.target.value)} />}</Field>
        {modeOptions.length > 1 && <Field id="at-mode" label="Register">{() => <Segmented label="Register type" value={mode} onChange={setMode} options={modeOptions} />}</Field>}
        {mode === 'subject' && <Field id="at-subject" label="Subject" required>{(a) => <Combobox id={a.id} value={subjectId} onChange={setSubjectId} options={subjects.map((x) => ({ value: x.subjectId, label: x.subjectName }))} loading={subjectAllocationsQuery.isPending} placeholder="Choose an assigned subject" emptyText="No subjects assigned to you in this section" />}</Field>}
      </Card>
      {accessError ? <ErrorState error={accessError} onRetry={() => mode === 'daily' ? sections.refetch() : subjectAllocationsQuery.refetch()} />
        : !sectionId ? <EmptyState title="Choose a class section" description="The register for that class opens here." />
        : mode === 'subject' && subjects.length === 0 ? <EmptyState title="No subject allocation in this section" description="Subject attendance is available only for subjects assigned to you." />
        : roster.isError ? <ErrorState error={roster.error} onRetry={() => roster.refetch()} />
        : roster.isPending ? <Skeleton className="h-48 w-full" />
        : students.length === 0 ? <EmptyState title="No active students in this section" description="Enrol students into the section first." />
        : (
          <>
            <div className="mb-3 flex flex-wrap items-center gap-2">
              {counts.map((c) => <Badge key={c.value} tone={c.tone}>{c.label} {c.n}</Badge>)}
              <span className="flex-1" />
              {savedKey === key && <span className="text-xs text-ink-3">Saved for this date</span>}
              <Button variant="secondary" onClick={() => setMarks(Object.fromEntries(students.map((s) => [s.id!, 'PRESENT'])))} disabled={!canSave}>Mark everyone present</Button>
              <Button onClick={save} disabled={!canSave || !has('ATTENDANCE_MARK')} loading={daily.isPending || bySubject.isPending}>Save register</Button>
            </div>
            <Card className="mb-3 space-y-3 p-4">
              <HidScanInput
                key={key}
                id="attendance-hid-scan"
                label="USB/Bluetooth HID student ID scanner"
                coordinator={scanCoordinator}
                enabled={sectionAllowed && students.length > 0 && !roster.isPending}
                onScan={async (result, signal) => resolveAttendanceCard(result.payload, signal)}
                onError={() => setScanError('The scan was incomplete or could not be verified. Resume input and retry.')}
              />
              {scanError && <p role="alert" className="text-sm text-danger">{scanError}</p>}
              {scannedStudentId && <p role="status" className="text-sm text-ink-2">Student identified. Review the highlighted roster row and mark attendance using the existing register controls.</p>}
            </Card>
            <Card className="divide-y divide-line">
              {students.map((s, i) => (
                <div key={s.id} className={cn('flex flex-wrap items-center gap-3 p-3', scannedStudentId === s.id && 'bg-surface-2')} aria-current={scannedStudentId === s.id ? 'true' : undefined}>
                  <span className="w-6 text-right text-xs text-ink-3">{i + 1}</span>
                  <div className="min-w-40 flex-1"><p className="text-sm font-medium text-ink">{fullName(s)}</p><p className="text-xs text-ink-3">{s.admissionNumber}</p></div>
                  <div role="radiogroup" aria-label={`Attendance for ${fullName(s)}`} className="flex gap-1.5">
                    {STATUSES.map((st) => (
                      <button key={st.value} type="button" role="radio" aria-checked={marks[s.id!] === st.value} onClick={() => setMarks((m) => ({ ...m, [s.id!]: st.value }))}
                        className={cn('min-w-[4.25rem] rounded-lg border px-2.5 py-1.5 text-xs font-medium transition-colors', marks[s.id!] === st.value ? st.on : 'border-line bg-surface text-ink-2 hover:bg-surface-2')}>{st.label}</button>
                    ))}
                  </div>
                </div>
              ))}
            </Card>
          </>
        )}
    </>
  )
}

/* ---------------------------------------------------------------- Report */
function EditDialog({ line, onClose }: { line: AttendanceLine | null; onClose: () => void }) {
  const update = useUpdateAttendance(), run = useRun(), refresh = useRefreshAttendance()
  const [status, setStatus] = useState<Status>('PRESENT'), [date, setDate] = useState('')
  useEffect(() => { if (line) { setStatus((line.status as Status) ?? 'PRESENT'); setDate(line.date ?? '') } }, [line])
  return (
    <Modal open={!!line} onOpenChange={(o) => !o && onClose()} size="sm" title="Correct this record"
      footer={<><Button variant="secondary" onClick={onClose}>Cancel</Button><Button loading={update.isPending} onClick={async () => { if (line?.id && await run(async () => { await update.mutateAsync({ recordId: line.id!, data: { status: status as AttendanceEntryStatus, date } }); await refresh() }, 'Record updated.')) onClose() }}>Save</Button></>}>
      <div className="space-y-4">
        <Field id="ed-status" label="Status" required>{(a) => <Select {...a} value={status} onChange={(e) => setStatus(e.target.value as Status)}>{STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}</Select>}</Field>
        <Field id="ed-date" label="Date" required>{(a) => <Input {...a} type="date" max={today()} value={date} onChange={(e) => setDate(e.target.value)} />}</Field>
      </div>
    </Modal>
  )
}

function ReportTab() {
  const { has } = usePermissions()
  const { date: fmt } = useLocale()
  const run = useRun(), refresh = useRefreshAttendance()
  const [from, setFrom] = useState(daysAgo(29)), [to, setTo] = useState(today())
  const [page, setPage] = useState(0)
  const q = useReportAttendance({ from, to }, { query: { placeholderData: keepPreviousData } })
  const names = useLoadDirectory({ criteria: {}, page: 0, size: 300 }, { query: { enabled: has('STUDENT_VIEW'), staleTime: 60_000, retry: false } })
  const nameOf = useMemo(() => new Map((names.data?.content ?? []).map((s) => [s.id, fullName(s)])), [names.data])
  const [editing, setEditing] = useState<AttendanceLine | null>(null), [removing, setRemoving] = useState<AttendanceLine | null>(null)
  const del = useDeleteAttendance()
  const rows = useMemo(() => [...(q.data?.records ?? [])].sort((a, b) => (b.date ?? '').localeCompare(a.date ?? '')), [q.data])
  const PAGE = 25
  const shown = rows.slice(page * PAGE, page * PAGE + PAGE)
  useEffect(() => setPage(0), [from, to])
  const columns: Column<AttendanceLine>[] = [
    { header: 'Student', primary: true, cell: (r) => nameOf.get(r.studentId) ?? <span className="text-ink-3">Student {r.studentId?.slice(0, 8)}</span> },
    { header: 'Date', cell: (r) => fmt(r.date) },
    { header: 'Register', cell: (r) => (r.subjectId ? 'Subject' : 'Daily') },
    { header: 'Status', cell: (r) => { const m = statusMeta(r.status); return <Badge tone={m?.tone}>{m?.label ?? r.status}</Badge> } },
    { header: '', className: 'w-10 text-right', cell: (r) => <RowMenu label="record" actions={[{ label: 'Correct record', hidden: !has('ATTENDANCE_UPDATE'), onSelect: () => setEditing(r) }, { label: 'Delete record', danger: true, separatorBefore: true, hidden: !has('ATTENDANCE_DELETE'), onSelect: () => setRemoving(r) }]} /> },
  ]
  return (
    <>
      <div className="mb-4 flex flex-wrap items-end gap-3">
        <Field id="rp-from" label="From">{(a) => <Input {...a} type="date" max={to} value={from} onChange={(e) => setFrom(e.target.value)} />}</Field>
        <Field id="rp-to" label="To">{(a) => <Input {...a} type="date" min={from} max={today()} value={to} onChange={(e) => setTo(e.target.value)} />}</Field>
        <span className="flex-1" />
        {has('ATTENDANCE_EXPORT') && <Button variant="secondary" onClick={() => run(() => downloadFile(`/attendance/report/export?from=${from}&to=${to}`, `attendance-${from}-to-${to}.csv`))}><Download className="h-4 w-4" aria-hidden />Export CSV</Button>}
      </div>
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} /> : q.isPending ? <Skeleton className="h-40 w-full" /> : (
        <>
          <div className="mb-4 grid gap-3 sm:grid-cols-4">{[['Present', q.data?.present, 'ok'], ['Absent', q.data?.absent, 'danger'], ['Late', q.data?.late, 'warn'], ['Excused', q.data?.excused, 'neutral']].map(([l, v]) => <Card key={l as string} className="p-4"><p className="text-xs text-ink-3">{l}</p><p className="mt-1 text-xl font-semibold tabular-nums text-ink">{v ?? 0}</p></Card>)}</div>
          {rows.length === 0 ? <EmptyState title="No attendance in this period" description="Pick different dates, or mark a register first." /> : <>
            <div className={q.isPlaceholderData ? 'opacity-60' : ''}><DataTable columns={columns} rows={shown} rowKey={(r) => r.id ?? ''} /></div>
            <Pagination page={page} meta={{ totalPages: Math.ceil(rows.length / PAGE), totalElements: rows.length }} size={PAGE} onPage={setPage} />
          </>}
        </>
      )}
      <EditDialog line={editing} onClose={() => setEditing(null)} />
      <ConfirmDialog open={!!removing} onOpenChange={(o) => !o && setRemoving(null)} danger title="Delete this record?" confirmLabel="Delete record" description="The student will show no attendance for that day until it is marked again."
        onConfirm={async () => { if (removing?.id) await run(async () => { await del.mutateAsync({ recordId: removing.id! }); await refresh() }, 'Record deleted.') }} />
    </>
  )
}

/* ---------------------------------------------------------------- Missed */
function MissedTab() {
  const { date } = useLocale()
  const [page, setPage] = useState(0)
  const q = useGetMissedAttendanceRecords({ page, size: 20 }, { query: { placeholderData: keepPreviousData } })
  const rows = q.data?.content ?? []
  const columns: Column<MissedAttendanceResponse>[] = [
    { header: 'Student', primary: true, cell: (r) => <div><p className="font-medium text-ink">{r.studentName || 'Student'}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div> },
    { header: 'Class', cell: (r) => r.classSectionName || <span className="text-ink-3">Not set</span> },
    { header: 'Date', cell: (r) => date(r.date) },
    { header: 'Status', cell: (r) => { const m = statusMeta(r.status); return <Badge tone={m?.tone}>{m?.label ?? r.status}</Badge> } },
  ]
  return q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
    : !q.isPending && rows.length === 0 ? <EmptyState title="Nothing missed" description="Students who were absent or late with no follow-up show here." />
    : <><div className={q.isPlaceholderData ? 'opacity-60' : ''}><DataTable columns={columns} rows={rows} rowKey={(r) => `${r.studentProfileId}|${r.date}|${r.classSectionId}`} loading={q.isPending} /></div><Pagination page={page} meta={q.data?.page} size={20} onPage={setPage} /></>
}

/* --------------------------------------------------------------- Student */
function StudentTab() {
  const { date } = useLocale()
  const isParentPortal = useIsParentPortal()
  const staffView = !isParentPortal
  const children = useGetMyChildrenCrossBranch({ query: { enabled: !staffView, retry: false } })
  const [studentId, setStudentId] = useState('')
  const [from, setFrom] = useState(daysAgo(89)), [to, setTo] = useState(today())
  const q = useGetStudentSummary(studentId, { from, to }, { query: { enabled: !!studentId } })
  const records = [...(q.data?.records ?? [])].sort((a, b) => (b.date ?? '').localeCompare(a.date ?? ''))
  return (
    <>
      <div className="mb-4 flex flex-wrap items-end gap-3">
        <div className="w-72"><Field id="st-student" label="Student">{(a) => staffView ? <StudentPicker id={a.id} value={studentId} onChange={(id) => setStudentId(id)} /> : <Select {...a} value={studentId} onChange={(e) => setStudentId(e.target.value)} placeholder={children.isPending ? 'Loading…' : 'Choose a child'}>{(children.data ?? []).map((c) => <option key={c.studentProfileId} value={c.studentProfileId}>{fullName(c)}</option>)}</Select>}</Field></div>
        <Field id="st-from" label="From">{(a) => <Input {...a} type="date" max={to} value={from} onChange={(e) => setFrom(e.target.value)} />}</Field>
        <Field id="st-to" label="To">{(a) => <Input {...a} type="date" min={from} max={today()} value={to} onChange={(e) => setTo(e.target.value)} />}</Field>
      </div>
      {!studentId ? <EmptyState title="Choose a student" description="Their attendance for the period shows here." />
        : q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} /> : q.isPending ? <Skeleton className="h-40 w-full" /> : (
          <>
            <div className="mb-4 grid gap-3 sm:grid-cols-4">{[['Present', q.data?.presentCount], ['Absent', q.data?.absentCount], ['Late', q.data?.lateCount], ['Excused', q.data?.excusedCount]].map(([l, v]) => <Card key={l as string} className="p-4"><p className="text-xs text-ink-3">{l}</p><p className="mt-1 text-xl font-semibold tabular-nums text-ink">{v ?? 0}</p></Card>)}</div>
            {records.length === 0 ? <EmptyState title="No records in this period" /> : <Card className="divide-y divide-line">{records.map((r) => { const m = statusMeta(r.status); return <div key={r.id} className="flex items-center justify-between p-3 text-sm"><span className="text-ink">{date(r.date)}{r.subjectId ? ' · subject' : ''}</span><Badge tone={m?.tone}>{m?.label ?? r.status}</Badge></div> })}</Card>}
          </>
        )}
    </>
  )
}

type Tab = 'mark' | 'report' | 'missed' | 'student'
export function AttendancePage() {
  const { has, hasAny, hasSchoolWide } = usePermissions()
  const isParentPortal = useIsParentPortal()
  const userId = useAuth((state) => state.user?.id)
  const attendanceSections = useSectionOptions(!isParentPortal && hasAny([
    'ATTENDANCE_VIEW', 'ATTENDANCE_MARK', 'ATTENDANCE_REPORT',
  ]))
  const attendanceAllocationsQuery = useQuery({
    queryKey: ['/attendance/subject-allocations'],
    queryFn: listAttendanceSubjectAllocations,
    enabled: !isParentPortal && hasAny(['ATTENDANCE_VIEW', 'ATTENDANCE_MARK', 'ATTENDANCE_REPORT']),
  })
  const organizationWideView = hasSchoolWide('ATTENDANCE_VIEW')
    || hasSchoolWide('ATTENDANCE_REPORT')
  const organizationWideMark = hasSchoolWide('ATTENDANCE_MARK')
  const hasAppointment = dailyAttendanceSections(attendanceSections.sections, userId, false).length > 0
  const hasDailyAttendance = organizationWideView || hasAppointment
  const hasDailyMark = organizationWideMark || hasAppointment
  const hasSubjectAttendance = visibleSubjectAllocations(
    attendanceAllocationsQuery.data ?? [], userId, organizationWideView,
  ).length > 0
  const hasSubjectMark = visibleSubjectAllocations(
    attendanceAllocationsQuery.data ?? [], userId, organizationWideMark,
  ).length > 0
  const hasDailyMissedAccess = hasSchoolWide('ATTENDANCE_VIEW') || hasAppointment
  const attendanceAccessPending = !isParentPortal && hasAny([
    'ATTENDANCE_VIEW', 'ATTENDANCE_MARK', 'ATTENDANCE_REPORT',
  ]) && (attendanceSections.loading || attendanceAllocationsQuery.isPending)
  const attendanceAccessError = attendanceSections.error ?? attendanceAllocationsQuery.error
  const tabs = ([
    !isParentPortal && has('ATTENDANCE_MARK') && (hasDailyMark || hasSubjectMark)
      && { value: 'mark' as Tab, label: 'Mark register' },
    !isParentPortal && hasAny(['ATTENDANCE_REPORT', 'ATTENDANCE_VIEW'])
      && (hasDailyAttendance || hasSubjectAttendance)
      && { value: 'report' as Tab, label: 'Report' },
    !isParentPortal && has('ATTENDANCE_VIEW') && hasDailyMissedAccess
      && { value: 'missed' as Tab, label: 'Missed' },
    isParentPortal && hasAny(['ATTENDANCE_VIEW'])
      ? { value: 'student' as Tab, label: 'My children' }
      : !isParentPortal && has('ATTENDANCE_VIEW') && (hasDailyAttendance || hasSubjectAttendance)
        && { value: 'student' as Tab, label: 'By student' },
  ].filter(Boolean)) as { value: Tab; label: string }[]
  const [tab, setTab] = useState<Tab>(tabs[0]?.value ?? 'student')
  const current = tabs.some((t) => t.value === tab) ? tab : tabs[0]?.value
  return (
    <>
      <PageHeader title="Attendance" description={isParentPortal ? 'Attendance for the children linked to your account.' : 'Mark registers, review who was in class, and fix mistakes.'} />
      {tabs.length === 0
        ? attendanceAccessPending ? <Skeleton className="h-40 w-full" />
          : attendanceAccessError ? <ErrorState error={attendanceAccessError} onRetry={() => {
            void attendanceSections.refetch()
            void attendanceAllocationsQuery.refetch()
          }} />
            : <EmptyState title="No assigned attendance responsibilities" description="Daily attendance requires an active Class Teacher appointment; subject attendance requires an assigned subject." />
        : <>
          <Tabs label="Attendance sections" value={current ?? 'student'} onChange={setTab} tabs={tabs} />
          {current === 'mark' && <MarkTab />}{current === 'report' && <ReportTab />}{current === 'missed' && <MissedTab />}{current === 'student' && <StudentTab />}
        </>}
    </>
  )
}
