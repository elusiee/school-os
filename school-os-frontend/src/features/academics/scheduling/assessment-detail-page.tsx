import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from '@tanstack/react-router'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { AlertTriangle, ArrowLeft, CheckCircle2, History, Plus, ShieldCheck, UserPlus, Users } from 'lucide-react'
import { useSectionOptions, useStaffOptions } from '../options'
import { SectionCheckboxes } from './components'
import { AssessmentPaperBuilder } from './assessment-paper-builder'
import {
  clock, INVIGILATOR_ROLES, isoDate, label, prettyDate, prettyDateTime,
  statusTone, type ScheduleStatus,
} from './model'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { ApiError } from '@/lib/api/errors'
import {
  getGetAssessmentQueryKey, getListAssessmentCandidatesQueryKey, getListAssessmentChangesQueryKey,
  getListAssessmentInvigilatorsQueryKey, getListAssessmentSessionsQueryKey, getListAssessmentsQueryKey,
  useAllocateAssessmentCandidates, useAssignAssessmentInvigilator, useBulkCreateAssessmentSessions,
  useCreateAssessmentSession, useCreateAssessmentVersion, useDeleteAssessmentSession,
  useGetAssessment, useListAssessmentCandidates, useListAssessmentChanges,
  useListAssessmentInvigilators, useListAssessmentSessions, usePublishAssessmentVersion,
  useRemoveAssessmentCandidate, useRemoveAssessmentInvigilator, useUpdateAssessmentSession,
  useValidateAssessmentVersion,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { useListSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useListVenues } from '@/lib/api/generated/endpoints/venue-controller/venue-controller'
import { useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import type {
  AssessmentCandidateResponse, AssessmentSessionResponse, AssessmentVersionResponse,
  ScheduleValidationResponse, ValidationIssueResponse,
} from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Combobox, Select } from '@/components/ui/controls'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { fullName } from '@/lib/format'

const toTime = (value?: string | null) => (value && value.length >= 5 ? value.slice(0, 5) : '08:00')
const withSeconds = (value: string) => (value.length === 5 ? `${value}:00` : value)

const sessionSchema = z.object({
  subjectIds: z.array(z.string()).min(1, 'Choose at least one subject'),
  assessmentDate: z.string().min(1, 'Choose a date'),
  startTime: z.string().min(1, 'Choose a start time'),
  endTime: z.string().min(1, 'Choose an end time'),
  venueId: z.string().optional(),
  classSectionIds: z.array(z.string()),
  notes: z.string().optional(),
  checkInOpensMinutesBefore: z.number().int().min(0).max(1440),
  lateCheckInMinutesAfter: z.number().int().min(0).max(120),
}).refine((v) => !v.startTime || !v.endTime || v.endTime > v.startTime, { path: ['endTime'], message: 'The end time must be after the start time' })
type SessionValues = z.infer<typeof sessionSchema>

function SessionDialog({ open, onOpenChange, assessmentId, session, defaultClassSectionIds, defaultDate, onSaved }: {
  open: boolean
  onOpenChange: (o: boolean) => void
  assessmentId: string
  session: AssessmentSessionResponse | null
  defaultClassSectionIds: string[]
  defaultDate: string
  onSaved: () => Promise<unknown>
}) {
  const run = useRun()
  const [submitError, setSubmitError] = useState<ApiError | null>(null)
  const create = useCreateAssessmentSession()
  const bulk = useBulkCreateAssessmentSessions()
  const update = useUpdateAssessmentSession()
  const subjects = useListSubjects({ includeArchived: false }, { query: { enabled: open } })
  const venues = useListVenues({ includeInactive: false }, { query: { enabled: open } })
  const { options: sectionOptions } = useSectionOptions(open)
  const { register, control, handleSubmit, reset, watch, setValue, formState: { errors, isSubmitting } } = useForm<SessionValues>({
    resolver: zodResolver(sessionSchema),
    defaultValues: { subjectIds: [], assessmentDate: defaultDate, startTime: '09:00', endTime: '10:00', venueId: '', classSectionIds: defaultClassSectionIds, notes: '', checkInOpensMinutesBefore: 30, lateCheckInMinutesAfter: 15 },
  })
  const subjectIds = watch('subjectIds')
  const classSectionIds = watch('classSectionIds')

  useEffect(() => {
    if (!open) return
    setSubmitError(null)
    reset({
      subjectIds: session?.subjectId ? [session.subjectId] : [],
      assessmentDate: isoDate(session?.assessmentDate) || defaultDate,
      startTime: toTime(session?.startTime),
      endTime: toTime(session?.endTime),
      venueId: session?.venueId ?? '',
      classSectionIds: session ? (session.classSections ?? []).map((c) => c.id!).filter(Boolean) : defaultClassSectionIds,
      notes: session?.notes ?? '',
      checkInOpensMinutesBefore: session?.checkInOpensMinutesBefore ?? 30,
      lateCheckInMinutesAfter: session?.lateCheckInMinutesAfter ?? 15,
    })
  }, [open, session, defaultDate, defaultClassSectionIds, reset])

  const submit = handleSubmit(async (values) => {
    setSubmitError(null)
    const base = {
      assessmentDate: values.assessmentDate,
      startTime: withSeconds(values.startTime),
      endTime: withSeconds(values.endTime),
      venueId: values.venueId || undefined,
      classSectionIds: values.classSectionIds,
      notes: values.notes?.trim() || undefined,
      checkInOpensMinutesBefore: values.checkInOpensMinutesBefore,
      lateCheckInMinutesAfter: values.lateCheckInMinutesAfter,
    }
    const ok = await run(async () => {
      if (session?.id) {
        await update.mutateAsync({ assessmentId, sessionId: session.id, data: { ...base, subjectId: values.subjectIds[0] } })
      } else if (values.subjectIds.length === 1) {
        await create.mutateAsync({ assessmentId, data: { ...base, subjectId: values.subjectIds[0] } })
      } else {
        await bulk.mutateAsync({ assessmentId, data: { sessions: values.subjectIds.map((subjectId) => ({ ...base, subjectId })) } })
      }
      await onSaved()
    }, session ? 'Session saved.' : values.subjectIds.length > 1 ? `${values.subjectIds.length} sessions added.` : 'Session added.',
    (error) => setSubmitError(error))
    if (ok) onOpenChange(false)
  })

  const subjectOptions = (subjects.data ?? []).filter((s) => s.id && s.isActive !== false)
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={session ? 'Edit session' : 'Add assessment sessions'}
      description={session ? 'Changes apply to the current draft. Published versions are never changed.' : 'Choose one subject for a single session, or several subjects to add them together at the same date, time and venue.'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="session-form" type="submit" loading={isSubmitting}>{session ? 'Save session' : 'Add session'}</Button></>}>
      <form id="session-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-[1fr_9rem]">
          <Field id="ses-date" label="Date" required error={errors.assessmentDate?.message}>{(a) => <Input {...a} type="date" {...register('assessmentDate')} />}</Field>
          <div className="grid grid-cols-2 gap-3">
            <Field id="ses-start" label="Starts" required error={errors.startTime?.message}>{(a) => <Input {...a} type="time" {...register('startTime')} />}</Field>
            <Field id="ses-end" label="Ends" required error={errors.endTime?.message}>{(a) => <Input {...a} type="time" {...register('endTime')} />}</Field>
          </div>
        </div>

        <Field id="ses-subjects" label={session ? 'Subject' : 'Subjects'} required error={errors.subjectIds?.message}
          hint={session ? 'A session covers one subject.' : 'Select several subjects to schedule them together.'}>
          {() => (
            <div className="max-h-44 space-y-1 overflow-y-auto rounded-lg border border-line p-2">
              {subjectOptions.length === 0 && <p className="px-2 py-1 text-sm text-ink-3">No subjects are available.</p>}
              {subjectOptions.map((subject) => {
                const checked = subjectIds.includes(subject.id!)
                return (
                  <label key={subject.id} className="flex cursor-pointer items-center gap-2 rounded-md px-2 py-1.5 text-sm text-ink hover:bg-surface-2">
                    <input
                      type="checkbox" checked={checked}
                      disabled={!!session && !checked}
                      onChange={(e) => {
                        if (session) setValue('subjectIds', e.target.checked ? [subject.id!] : [])
                        else setValue('subjectIds', e.target.checked ? [...subjectIds, subject.id!] : subjectIds.filter((id) => id !== subject.id))
                      }}
                      className="h-4 w-4 rounded border-line"
                    />
                    <span className="truncate">{subject.name ?? 'Subject'}{subject.code ? ` · ${subject.code}` : ''}</span>
                  </label>
                )
              })}
            </div>
          )}
        </Field>

        <Field id="ses-venue" label="Room" hint="Optional. Only active rooms in this branch are offered.">
          {(a) => <Controller control={control} name="venueId" render={({ field }) => (
            <Combobox {...a} value={field.value ?? ''} onChange={field.onChange} loading={venues.isPending} clearable placeholder="No room"
              options={(venues.data ?? []).filter((v) => v.id && v.isActive !== false).map((v) => ({ value: v.id!, label: v.name ?? 'Room', hint: `${label(v.venueType)}${v.capacity ? ` · ${v.capacity} seats` : ''}` }))} />
          )} />}
        </Field>

        <Field id="ses-classes" label="Class sections" hint="Leave empty when the session is not tied to particular classes.">
          {() => <SectionCheckboxes options={sectionOptions} value={classSectionIds} onChange={(next) => setValue('classSectionIds', next)} />}
        </Field>

        <Field id="ses-notes" label="Notes" hint="Optional. Shown to administrators only.">{(a) => <Input {...a} {...register('notes')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="ses-checkin-opens" label="Check-in opens before start" hint="0 to 1440 minutes before the sitting.">
            {(a) => <Input {...a} type="number" min={0} max={1440} step={1} {...register('checkInOpensMinutesBefore', { valueAsNumber: true })} />}
          </Field>
          <Field id="ses-late-checkin" label="Late check-in cutoff" hint="0 to 120 minutes after the sitting starts.">
            {(a) => <Input {...a} type="number" min={0} max={120} step={1} {...register('lateCheckInMinutesAfter', { valueAsNumber: true })} />}
          </Field>
        </div>
        {submitError && <ScheduleConflictPanel error={submitError} />}
      </form>
    </Modal>
  )
}

export function ScheduleConflictPanel({ error }: { error: ApiError }) {
  if (error.issues.length === 0) return null
  return (
    <Card role="alert" aria-live="assertive" className="border-danger/40 bg-danger/5 p-4">
      <div className="flex items-start gap-2">
        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-danger" aria-hidden />
        <div className="min-w-0">
          <h3 className="text-sm font-semibold text-ink">
            Cannot save this assessment session. {error.issues.length} scheduling issue{error.issues.length === 1 ? '' : 's'} found.
          </h3>
          <ol className="mt-3 space-y-3">
            {error.issues.map((issue, index) => (
              <li key={`${issue.code ?? 'issue'}-${index}`} className="rounded-lg border border-line bg-surface p-3">
                <p className="text-sm font-medium text-ink">{conflictTitle(issue)}</p>
                <p className="mt-1 text-sm text-ink-2">{issue.message ?? 'The schedule could not be validated.'}</p>
                {issue.conflictDetails && <ConflictDetails issue={issue} />}
              </li>
            ))}
          </ol>
        </div>
      </div>
    </Card>
  )
}

function conflictTitle(issue: ValidationIssueResponse) {
  switch (issue.code) {
    case 'CLASS_SESSION_OVERLAP': return 'Class-section conflict'
    case 'VENUE_SESSION_OVERLAP': return 'Room conflict'
    case 'INVIGILATOR_SESSION_OVERLAP': return 'Invigilator conflict'
    case 'STUDENT_SESSION_OVERLAP': return 'Candidate overlap'
    default: return label(issue.code)
  }
}

function ConflictDetails({ issue }: { issue: ValidationIssueResponse }) {
  const details = issue.conflictDetails
  if (!details) return null
  return (
    <div className="mt-2 space-y-2 text-xs text-ink-2">
      {(details.resourceName || details.resourceType) && (
        <p>
          {details.resourceType === 'CLASS_SECTION' ? 'Class section' : details.resourceType === 'VENUE' ? 'Room' : label(details.resourceType)}:
          {' '}{details.resourceName ?? label(details.resourceType)}
        </p>
      )}
      {typeof details.overlappingCandidateCount === 'number' && (
        <p>{details.overlappingCandidateCount} candidate{details.overlappingCandidateCount === 1 ? '' : 's'} overlap; student details are not shown.</p>
      )}
      {(details.sessions ?? []).map((session, index) => (
        <div key={session.sessionId ?? index} className="rounded-md bg-surface-2 px-3 py-2">
          <p className="font-medium text-ink">
            {session.assessmentName ?? 'Assessment session'}
            {session.subjectName ? ` · ${session.subjectName}` : ''}
          </p>
          <p>
            {prettyDate(session.assessmentDate)} · {clock(session.startTime)}–{clock(session.endTime)}
            {session.classSections?.length ? ` · ${session.classSections.join(', ')}` : ''}
            {session.venueName ? ` · ${session.venueName}` : ''}
          </p>
          {session.sessionId && <p className="mt-0.5 break-all text-ink-3">Session ID: {session.sessionId}</p>}
        </div>
      ))}
      {(details.relatedSchedules ?? []).map((schedule, index) => (
        <div key={schedule.scheduleId ?? index} className="rounded-md bg-surface-2 px-3 py-2">
          <p className="font-medium text-ink">
            {schedule.name ?? label(schedule.scheduleType)}
            {schedule.subjectName ? ` · ${schedule.subjectName}` : ''}
          </p>
          <p>
            {prettyDate(schedule.date)} · {clock(schedule.startTime)}–{clock(schedule.endTime)}
            {schedule.classSections?.length ? ` · ${schedule.classSections.join(', ')}` : ''}
            {schedule.venueName ? ` · ${schedule.venueName}` : ''}
          </p>
          {schedule.scheduleId && <p className="mt-0.5 break-all text-ink-3">Schedule ID: {schedule.scheduleId}</p>}
        </div>
      ))}
    </div>
  )
}

function ValidationPanel({ result }: { result: ScheduleValidationResponse }) {
  return (
    <Card className={`mt-4 p-4 ${result.valid ? 'border-ok/40' : 'border-danger/40'}`}>
      <div className="flex items-center gap-2 text-sm font-medium text-ink">
        {result.valid ? <CheckCircle2 className="h-4 w-4 text-ok" aria-hidden /> : <AlertTriangle className="h-4 w-4 text-danger" aria-hidden />}
        {result.valid ? 'This version is valid and can be published.' : 'Fix these before publishing.'}
      </div>
      {(result.errors ?? []).length > 0 && (
        <ol className="mt-3 space-y-2">
          {(result.errors ?? []).map((issue, index) => (
            <li key={`${issue.code}-${index}`} className="rounded-lg border border-danger/20 bg-surface p-3">
              <p className="text-sm font-medium text-danger">{label(issue.code)}</p>
              {issue.message && <p className="mt-1 text-sm text-ink-2">{issue.message}</p>}
              {issue.conflictDetails && <ConflictDetails issue={issue} />}
            </li>
          ))}
        </ol>
      )}
      {(result.warnings ?? []).length > 0 && (
        <ul className="mt-3 space-y-1.5 text-sm text-warn">
          {(result.warnings ?? []).map((e, i) => <li key={`${e.code}-${i}`}><span className="font-medium">{label(e.code)}</span>{e.message ? ` — ${e.message}` : ''}</li>)}
        </ul>
      )}
      <p className="mt-3 text-xs text-ink-3">Checked {prettyDateTime(result.validatedAt)}</p>
    </Card>
  )
}

function CandidatesDialog({ open, onOpenChange, assessmentId, session, onSaved }: {
  open: boolean
  onOpenChange: (o: boolean) => void
  assessmentId: string
  session: AssessmentSessionResponse | null
  onSaved: () => Promise<unknown>
}) {
  const { has } = usePermissions()
  const run = useRun()
  const refresh = useRefresh()
  const sessionId = session?.id ?? ''
  const candidates = useListAssessmentCandidates(assessmentId, sessionId, { query: { enabled: open && !!sessionId } })
  const venues = useListVenues({ includeInactive: true }, { query: { enabled: open } })
  const allocate = useAllocateAssessmentCandidates()
  const remove = useRemoveAssessmentCandidate()
  const [search, setSearch] = useState('')
  const directory = useLoadDirectory({ criteria: { nameOrId: search }, page: 0, size: 8 }, { query: { enabled: open && !!search.trim() && has('STUDENT_VIEW') } })
  const [busy, setBusy] = useState(false)
  const venue = (venues.data ?? []).find((v) => v.id === session?.venueId)
  const rows = candidates.data ?? []
  const included = rows.filter((c) => c.included).length
  const classSectionIds = (session?.classSections ?? []).map((c) => c.id!).filter(Boolean)

  useEffect(() => { if (!open) setSearch('') }, [open])

  const reload = async () => {
    await refresh(getListAssessmentCandidatesQueryKey(assessmentId, sessionId), getListAssessmentSessionsQueryKey(assessmentId, { versionId: undefined }))
    await onSaved()
  }

  const derive = async () => {
    if (!sessionId || classSectionIds.length === 0) return
    setBusy(true)
    await run(async () => {
      await allocate.mutateAsync({ assessmentId, sessionId, data: { classSectionIds, recreateClassDerived: true } })
      await reload()
    }, 'Candidates derived from the class sections.')
    setBusy(false)
  }

  const add = async (studentProfileId: string) => {
    setBusy(true)
    await run(async () => {
      await allocate.mutateAsync({ assessmentId, sessionId, data: { addStudentProfileIds: [studentProfileId] } })
      setSearch('')
      await reload()
    }, 'Candidate added.')
    setBusy(false)
  }

  return (
    <Modal open={open} onOpenChange={onOpenChange} title={`Candidates · ${session?.subjectName ?? 'Session'}`} size="lg"
      description="Class-derived candidates can be combined with individual additions. Removing a candidate keeps the history in the version."
      footer={<Button variant="secondary" onClick={() => onOpenChange(false)}>Close</Button>}>
      <div className="space-y-4">
        <div className="flex flex-wrap items-center gap-3 rounded-lg border border-line bg-surface-2 px-3 py-2.5 text-sm">
          <span className="font-medium text-ink">{included} candidate{included === 1 ? '' : 's'}</span>
          {venue?.capacity != null && <span className={included > venue.capacity ? 'text-danger' : 'text-ink-2'}>Capacity {venue.capacity}{included > venue.capacity ? ' · over capacity' : ''}</span>}
          {classSectionIds.length > 0 && <Button size="sm" variant="secondary" className="ml-auto" loading={busy} onClick={derive}>Include students from classes</Button>}
        </div>

        {has('STUDENT_VIEW') && (
          <div className="space-y-2">
            <label htmlFor="cand-search" className="block text-sm font-medium text-ink">Add a student individually</label>
            <Input id="cand-search" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Search by name or admission number" />
            {search.trim() && (
              <div className="rounded-lg border border-line">
                {directory.isPending ? <p className="px-3 py-2 text-sm text-ink-3">Searching…</p>
                  : (directory.data?.content ?? []).length === 0 ? <p className="px-3 py-2 text-sm text-ink-3">No matching students.</p>
                  : (directory.data?.content ?? []).map((student) => (
                    <div key={student.id} className="flex items-center justify-between gap-3 border-b border-line px-3 py-2 last:border-b-0">
                      <div className="min-w-0"><p className="truncate text-sm font-medium text-ink">{fullName(student)}</p><p className="text-xs text-ink-3">{student.admissionNumber ?? '-'}</p></div>
                      <Button size="sm" variant="secondary" disabled={busy || rows.some((c) => c.studentProfileId === student.id && c.included)} onClick={() => void add(student.id!)}>Add</Button>
                    </div>
                  ))}
              </div>
            )}
          </div>
        )}

        {candidates.isError ? <ErrorState error={candidates.error} onRetry={() => candidates.refetch()} />
          : candidates.isPending ? <Skeleton className="h-32" />
          : rows.length === 0 ? <EmptyState title="No candidates yet" description={classSectionIds.length ? 'Derive them from the session classes or add individual students.' : 'Add class sections to this session or add individual students.'} />
          : (
            <ul className="max-h-72 divide-y divide-line overflow-y-auto rounded-lg border border-line">
              {rows.map((candidate: AssessmentCandidateResponse) => (
                <li key={candidate.id} className="flex items-center gap-3 px-3 py-2.5">
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium text-ink">{[candidate.firstName, candidate.lastName].filter(Boolean).join(' ') || 'Student'}</p>
                    <p className="text-xs text-ink-3">{candidate.admissionNumber ?? '-'} · {label(candidate.source)}</p>
                  </div>
                  <Badge tone={candidate.included ? 'ok' : 'warn'}>{candidate.included ? 'Included' : 'Excluded'}</Badge>
                  {candidate.included && (
                    <Button size="sm" variant="secondary" disabled={busy} onClick={async () => {
                      setBusy(true)
                      await run(async () => { await remove.mutateAsync({ assessmentId, sessionId, candidateId: candidate.id! }); await reload() }, 'Candidate removed.')
                      setBusy(false)
                    }}>Remove</Button>
                  )}
                </li>
              ))}
            </ul>
          )}
      </div>
    </Modal>
  )
}

function InvigilatorsDialog({ open, onOpenChange, assessmentId, session, onSaved }: {
  open: boolean
  onOpenChange: (o: boolean) => void
  assessmentId: string
  session: AssessmentSessionResponse | null
  onSaved: () => Promise<unknown>
}) {
  const run = useRun()
  const refresh = useRefresh()
  const sessionId = session?.id ?? ''
  const staff = useStaffOptions(open)
  const invigilators = useListAssessmentInvigilators(assessmentId, sessionId, { query: { enabled: open && !!sessionId } })
  const assign = useAssignAssessmentInvigilator()
  const remove = useRemoveAssessmentInvigilator()
  const [userId, setUserId] = useState('')
  const [role, setRole] = useState('INVIGILATOR')
  const [busy, setBusy] = useState(false)
  const rows = invigilators.data ?? []

  useEffect(() => { if (!open) { setUserId(''); setRole('INVIGILATOR') } }, [open])

  const reload = async () => {
    await refresh(getListAssessmentInvigilatorsQueryKey(assessmentId, sessionId), getListAssessmentSessionsQueryKey(assessmentId, { versionId: undefined }))
    await onSaved()
  }

  return (
    <Modal open={open} onOpenChange={onOpenChange} title={`Invigilators · ${session?.subjectName ?? 'Session'}`} size="lg"
      description="Staff can hold more than one invigilation. One person can be marked as chief invigilator."
      footer={<Button variant="secondary" onClick={() => onOpenChange(false)}>Close</Button>}>
      <div className="space-y-4">
        {staff.unavailable ? <p className="rounded-lg border border-warn/40 bg-warn-soft px-3 py-2 text-sm text-warn">You cannot see the staff list, so invigilators cannot be changed here.</p> : (
          <div className="flex flex-wrap items-end gap-3 rounded-lg border border-line bg-surface-2 p-3">
            <div className="min-w-[14rem] flex-1">
              <label htmlFor="inv-person" className="mb-1 block text-xs font-medium text-ink-2">Staff member</label>
              <Combobox id="inv-person" value={userId} onChange={setUserId} loading={staff.loading} options={staff.options.filter((o) => !rows.some((r) => r.userId === o.value))} placeholder="Search staff…" />
            </div>
            <div className="w-40">
              <label htmlFor="inv-role" className="mb-1 block text-xs font-medium text-ink-2">Role</label>
              <Select id="inv-role" value={role} onChange={(e) => setRole(e.target.value)}>{INVIGILATOR_ROLES.map((r) => <option key={r} value={r}>{label(r)}</option>)}</Select>
            </div>
            <Button disabled={!userId || busy} onClick={async () => {
              if (!userId) return
              setBusy(true)
              await run(async () => {
                await assign.mutateAsync({ assessmentId, sessionId, data: { userId, role: role as never } })
                setUserId('')
                await reload()
              }, 'Invigilator assigned.')
              setBusy(false)
            }}><UserPlus className="h-4 w-4" aria-hidden />Assign</Button>
          </div>
        )}

        {invigilators.isError ? <ErrorState error={invigilators.error} onRetry={() => invigilators.refetch()} />
          : invigilators.isPending ? <Skeleton className="h-24" />
          : rows.length === 0 ? <EmptyState title="No invigilators assigned" description="Assign at least one person before publishing an examination session." />
          : (
            <ul className="divide-y divide-line rounded-lg border border-line">
              {rows.map((invigilator) => (
                <li key={invigilator.id} className="flex items-center gap-3 px-3 py-2.5">
                  <div className="min-w-0 flex-1"><p className="truncate text-sm font-medium text-ink">{invigilator.name ?? 'Staff member'}</p><p className="text-xs text-ink-3">{label(invigilator.role)}</p></div>
                  {invigilator.role === 'CHIEF' && <Badge tone="brand">Chief</Badge>}
                  <Button size="sm" variant="secondary" disabled={busy} onClick={async () => {
                    setBusy(true)
                    await run(async () => { await remove.mutateAsync({ assessmentId, sessionId, invigilatorId: invigilator.id! }); await reload() }, 'Invigilator removed.')
                    setBusy(false)
                  }}>Remove</Button>
                </li>
              ))}
            </ul>
          )}
      </div>
    </Modal>
  )
}

export function AssessmentDetailPage() {
  const { assessmentId } = useParams({ strict: false }) as { assessmentId: string }
  const slug = useAuth((s) => s.tenantSlug)!
  const { has } = usePermissions()
  const run = useRun()
  const refresh = useRefresh()
  const detail = useGetAssessment(assessmentId)
  const changes = useListAssessmentChanges(assessmentId)
  const versions = detail.data?.versions ?? []
  const assessment = detail.data?.assessment
  const [versionId, setVersionId] = useState('')
  const [validation, setValidation] = useState<ScheduleValidationResponse | null>(null)
  const [sessionDialog, setSessionDialog] = useState<{ session: AssessmentSessionResponse | null } | null>(null)
  const [sessionToDelete, setSessionToDelete] = useState<AssessmentSessionResponse | null>(null)
  const [candidatesFor, setCandidatesFor] = useState<AssessmentSessionResponse | null>(null)
  const [invigilatorsFor, setInvigilatorsFor] = useState<AssessmentSessionResponse | null>(null)
  const [publishOpen, setPublishOpen] = useState(false)
  const [correctionDraftOpen, setCorrectionDraftOpen] = useState(false)
  const [correctionReason, setCorrectionReason] = useState('')
  const [correctionReasonError, setCorrectionReasonError] = useState('')
  const [paperOpen, setPaperOpen] = useState(false)
  const createVersion = useCreateAssessmentVersion()
  const validate = useValidateAssessmentVersion()
  const publish = usePublishAssessmentVersion()
  const removeSession = useDeleteAssessmentSession()

  useEffect(() => {
    if (versionId || versions.length === 0) return
    setVersionId(versions[0].id ?? '')
  }, [versionId, versions])

  const latest = versions[0]
  const selectedVersion = versions.find((v) => v.id === versionId)
  const latestEditable = latest?.status === 'DRAFT' || latest?.status === 'VALIDATED'
  const viewingLatest = !!latest?.id && latest.id === versionId
  const canEdit = latestEditable && viewingLatest && has('ASSESSMENT_UPDATE')
  const sessionsQuery = useListAssessmentSessions(assessmentId, { versionId: versionId || undefined }, { query: { enabled: !!versionId } })
  const sessions = useMemo(() => [...(sessionsQuery.data ?? [])].sort((a, b) => {
    const d = isoDate(a.assessmentDate).localeCompare(isoDate(b.assessmentDate))
    return d !== 0 ? d : (a.startTime ?? '').localeCompare(b.startTime ?? '')
  }), [sessionsQuery.data])
  const defaultClassSectionIds = useMemo(() => (assessment?.classSections ?? []).map((c) => c.id!).filter(Boolean), [assessment?.classSections])
  const defaultDate = useMemo(() => {
    const today = new Date().toISOString().slice(0, 10)
    if (!assessment?.startDate || !assessment?.endDate) return today
    if (today < isoDate(assessment.startDate)) return isoDate(assessment.startDate)
    if (today > isoDate(assessment.endDate)) return isoDate(assessment.endDate)
    return today
  }, [assessment?.startDate, assessment?.endDate])

  const reload = async () => {
    await refresh(
      getGetAssessmentQueryKey(assessmentId),
      getListAssessmentSessionsQueryKey(assessmentId, { versionId: versionId || undefined }),
      getListAssessmentChangesQueryKey(assessmentId),
      getListAssessmentsQueryKey(),
    )
  }

  const createCorrectionDraft = async () => {
    const reason = correctionReason.trim()
    if (!reason) {
      setCorrectionReasonError('Enter a reason for this correction.')
      return
    }

    let createdVersionId = ''
    const ok = await run(async () => {
      const created = await createVersion.mutateAsync({ assessmentId, data: { reason } })
      createdVersionId = created.version?.id ?? ''
      await reload()
    }, 'New correction draft created.')
    if (ok && createdVersionId) {
      setVersionId(createdVersionId)
      setCorrectionDraftOpen(false)
      setCorrectionReason('')
      setCorrectionReasonError('')
    }
  }

  if (detail.isError) return <><BackLink slug={slug} /><ErrorState error={detail.error} onRetry={() => detail.refetch()} /></>
  if (detail.isPending) return <><BackLink slug={slug} /><Skeleton className="h-56 w-full" /></>
  if (!assessment) return <><BackLink slug={slug} /><EmptyState title="Assessment not found" /></>

  return (
    <>
      <BackLink slug={slug} />
      <PageHeader title={assessment.name ?? 'Assessment'}
        description={`${label(assessment.assessmentType)} · ${assessment.academicSessionName ?? '-'} · ${assessment.termName ?? '-'} · ${prettyDate(assessment.startDate)}${isoDate(assessment.endDate) !== isoDate(assessment.startDate) ? ` – ${prettyDate(assessment.endDate)}` : ''}`}
        actions={
          <div className="flex flex-wrap gap-2">
            {canEdit && <Button variant="secondary" onClick={() => setSessionDialog({ session: null })}><Plus className="h-4 w-4" aria-hidden />Add sessions</Button>}
            {viewingLatest && latestEditable && has('ASSESSMENT_UPDATE') && <Button variant="secondary" loading={validate.isPending} onClick={async () => {
              if (!versionId) return
              const result = await run(async () => { const r = await validate.mutateAsync({ assessmentId, versionId }); setValidation(r); await reload(); return r }, 'Validation finished.')
              if (!result) setValidation(null)
            }}><ShieldCheck className="h-4 w-4" aria-hidden />Validate</Button>}
            {viewingLatest && latestEditable && has('ASSESSMENT_PUBLISH') && <Button onClick={() => setPublishOpen(true)}>Publish version {latest?.versionNumber}</Button>}
            {!!selectedVersion && has('QUESTION_BANK_VIEW') && <Button variant="secondary" onClick={() => setPaperOpen((open) => !open)}>
              {paperOpen ? 'Close paper builder' : canEdit ? 'Build paper' : 'View paper'}
            </Button>}
          </div>
        } />

      <Card className="mb-5 p-4">
        <div className="flex flex-wrap items-end gap-3">
          <div className="w-56">
            <label htmlFor="as-version" className="mb-1 block text-xs font-medium text-ink-2">Version</label>
            <Select id="as-version" value={versionId} onChange={(e) => { setVersionId(e.target.value); setValidation(null) }}>
              {versions.map((v) => <option key={v.id} value={v.id}>Version {v.versionNumber} · {label(v.status)}</option>)}
            </Select>
          </div>
          <div className="flex items-center gap-2 pb-0.5">
            {selectedVersion && <Badge tone={statusTone(selectedVersion.status as ScheduleStatus)}>{label(selectedVersion.status)}</Badge>}
            {selectedVersion?.publishedAt && <span className="text-xs text-ink-3">Published {prettyDateTime(selectedVersion.publishedAt)}{selectedVersion.publishedByName ? ` by ${selectedVersion.publishedByName}` : ''}</span>}
            {selectedVersion?.validatedAt && !selectedVersion.publishedAt && <span className="text-xs text-ink-3">Validated {prettyDateTime(selectedVersion.validatedAt)}</span>}
          </div>
          <div className="ml-auto flex flex-wrap gap-2">
            {viewingLatest && !latestEditable && has('ASSESSMENT_UPDATE') && <Button variant="secondary" size="sm" onClick={() => {
              setCorrectionReason('')
              setCorrectionReasonError('')
              setCorrectionDraftOpen(true)
            }}><Plus className="h-4 w-4" aria-hidden />New draft</Button>}
            {!viewingLatest && <span className="self-center text-xs text-ink-3">Viewing an older version. Choose the latest version to make changes.</span>}
          </div>
        </div>
        <p className="mt-3 text-xs text-ink-3">{sessions.length} session{sessions.length === 1 ? '' : 's'} in this version. Published versions keep their candidate and invigilator assignments as they were.</p>
      </Card>

      {paperOpen && versionId && <AssessmentPaperBuilder
        assessmentId={assessmentId} versionId={versionId} canEdit={canEdit}
        academicSessionId={assessment.academicSessionId ?? ''} termId={assessment.termId ?? ''}
      />}

      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-sm font-semibold uppercase tracking-wide text-ink-3">Sessions</h2>
        {!latestEditable && <p className="text-xs text-ink-3">The latest version is published. Create a draft to add or change sessions.</p>}
      </div>

      {sessionsQuery.isError ? <ErrorState error={sessionsQuery.error} onRetry={() => sessionsQuery.refetch()} />
        : sessionsQuery.isPending ? <Skeleton className="h-40" />
        : sessions.length === 0 ? <EmptyState title="No sessions in this version" description={canEdit ? 'Add the first examination session.' : 'This version has no sessions.'} action={canEdit ? <Button onClick={() => setSessionDialog({ session: null })}><Plus className="h-4 w-4" aria-hidden />Add sessions</Button> : undefined} />
        : (
          <Card className="divide-y divide-line">
            {sessions.map((session) => (
              <div key={session.id} className="flex flex-wrap items-center gap-3 px-4 py-3">
                <div className="min-w-[12rem] flex-1">
                  <p className="font-medium text-ink">{session.subjectName ?? 'Session'}{session.subjectCode ? ` · ${session.subjectCode}` : ''}</p>
                  <p className="text-xs text-ink-2">{prettyDate(session.assessmentDate)} · {clock(session.startTime)}–{clock(session.endTime)}{session.durationMinutes ? ` · ${session.durationMinutes} min` : ''}{session.venueName ? ` · ${session.venueName}` : ''}</p>
                  <p className="mt-0.5 text-xs text-ink-3">{(session.classSections ?? []).map((c) => c.name).filter(Boolean).join(', ') || 'No classes'}</p>
                </div>
                <div className="flex flex-wrap items-center gap-2 text-xs text-ink-2">
                  <Badge tone="neutral" className="gap-1"><Users className="h-3 w-3" aria-hidden />{session.candidateCount ?? 0} candidates</Badge>
                  <span>{(session.invigilators ?? []).length} invigilator{(session.invigilators ?? []).length === 1 ? '' : 's'}</span>
                </div>
                {canEdit && <RowMenu label={session.subjectName ?? 'session'} actions={[
                  { label: 'Edit session', onSelect: () => setSessionDialog({ session }) },
                  { label: 'Manage candidates', hidden: !has('ASSESSMENT_MANAGE_CANDIDATES'), onSelect: () => setCandidatesFor(session) },
                  { label: 'Manage invigilators', hidden: !has('ASSESSMENT_MANAGE_INVIGILATORS'), onSelect: () => setInvigilatorsFor(session) },
                  { label: 'Remove session', danger: true, separatorBefore: true, onSelect: () => setSessionToDelete(session) },
                ]} />}
              </div>
            ))}
          </Card>
        )}

      {validation && <ValidationPanel result={validation} />}

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Card className="overflow-hidden">
          <div className="border-b border-line bg-surface-2 px-4 py-3 text-xs font-medium uppercase tracking-wide text-ink-3">Version history</div>
          {versions.length === 0 ? <p className="px-4 py-4 text-sm text-ink-3">No versions yet.</p> : (
            <ul className="divide-y divide-line">
              {versions.map((v: AssessmentVersionResponse) => (
                <li key={v.id} className="flex flex-wrap items-center justify-between gap-2 px-4 py-3 text-sm">
                  <span className="font-medium text-ink">Version {v.versionNumber}</span>
                  <Badge tone={statusTone(v.status as ScheduleStatus)}>{label(v.status)}</Badge>
                  <span className="text-ink-2">{v.sessionCount ?? 0} sessions</span>
                  <Button variant="secondary" size="sm" onClick={() => { setVersionId(v.id ?? ''); setValidation(null) }}>View</Button>
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card className="overflow-hidden">
          <div className="flex items-center gap-2 border-b border-line bg-surface-2 px-4 py-3 text-xs font-medium uppercase tracking-wide text-ink-3"><History className="h-3.5 w-3.5" aria-hidden />Change history</div>
          {changes.isPending ? <div className="space-y-2 p-4"><Skeleton className="h-4 w-2/3" /><Skeleton className="h-4 w-1/2" /></div>
            : changes.isError ? <div className="p-4"><ErrorState error={changes.error} onRetry={() => changes.refetch()} /></div>
            : (changes.data ?? []).length === 0 ? <p className="px-4 py-4 text-sm text-ink-3">No changes recorded yet.</p>
            : (
              <ul className="max-h-72 divide-y divide-line overflow-y-auto">
                {(changes.data ?? []).map((change) => (
                  <li key={change.id} className="px-4 py-2.5">
                    <p className="text-sm text-ink"><span className="font-medium">{label(change.changeType)}</span>{change.details ? ` — ${change.details}` : ''}</p>
                    <p className="text-xs text-ink-3">{change.actorName ?? 'System'} · {prettyDateTime(change.createdAt)}</p>
                  </li>
                ))}
              </ul>
            )}
        </Card>
      </div>

      <SessionDialog
        open={!!sessionDialog} onOpenChange={(o) => !o && setSessionDialog(null)}
        assessmentId={assessmentId} session={sessionDialog?.session ?? null}
        defaultClassSectionIds={defaultClassSectionIds} defaultDate={defaultDate} onSaved={reload}
      />
      <CandidatesDialog
        open={!!candidatesFor} onOpenChange={(o) => !o && setCandidatesFor(null)}
        assessmentId={assessmentId} session={candidatesFor} onSaved={reload}
      />
      <InvigilatorsDialog
        open={!!invigilatorsFor} onOpenChange={(o) => !o && setInvigilatorsFor(null)}
        assessmentId={assessmentId} session={invigilatorsFor} onSaved={reload}
      />
      <ConfirmDialog
        open={!!sessionToDelete} onOpenChange={(o) => !o && setSessionToDelete(null)} danger
        title={`Remove ${sessionToDelete?.subjectName ?? 'this session'}?`}
        description="The session, its candidates and invigilators are removed from the current draft. A published version is never changed."
        confirmLabel="Remove session"
        onConfirm={async () => {
          if (!sessionToDelete?.id) return
          await run(async () => { await removeSession.mutateAsync({ assessmentId, sessionId: sessionToDelete.id! }); await reload() }, 'Session removed.')
        }}
      />
      <ConfirmDialog
        open={publishOpen} onOpenChange={setPublishOpen}
        title={`Publish version ${latest?.versionNumber ?? ''}?`}
        description="The version is validated first. Once published it becomes the assessment schedule everyone sees and can no longer be edited. Earlier published versions remain as history."
        confirmLabel="Validate and publish"
        onConfirm={async () => {
          if (!versionId) return
          await run(async () => { await publish.mutateAsync({ assessmentId, versionId }); await reload(); setValidation(null) }, 'Assessment published.')
        }}
      />
      <Modal
        open={correctionDraftOpen}
        onOpenChange={setCorrectionDraftOpen}
        title="Create correction draft"
        description="A reason is required and will be recorded in the assessment version history."
        footer={<>
          <Button variant="secondary" onClick={() => setCorrectionDraftOpen(false)} disabled={createVersion.isPending}>Cancel</Button>
          <Button loading={createVersion.isPending} onClick={() => void createCorrectionDraft()}>Create draft</Button>
        </>}
      >
        <Field
          id="assessment-correction-reason"
          label="Reason for correction"
          required
          hint="Explain why this published assessment needs a new draft."
          error={correctionReasonError}
        >
          {(a) => <Textarea
            {...a}
            rows={4}
            maxLength={2000}
            value={correctionReason}
            onChange={(event) => {
              setCorrectionReason(event.target.value)
              setCorrectionReasonError('')
            }}
          />}
        </Field>
      </Modal>
    </>
  )
}

function BackLink({ slug }: { slug: string }) {
  return <Link to={`/${slug}/academics/assessments` as never} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />All assessments</Link>
}
