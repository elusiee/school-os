import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from '@tanstack/react-router'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { ArrowLeft, CheckCircle2, AlertTriangle, Plus, ShieldCheck } from 'lucide-react'
import { useSectionOptions } from '../options'
import { WeeklyGrid } from './components'
import {
  DAYS, SCHOOL_DAYS, clock, label, periodsFromSnapshot, prettyDateTime, statusTone,
  type Day,
} from './model'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useStaffOptions } from '../options'
import {
  getGetTimetableQueryKey, getListTimetableEntriesQueryKey, getListTimetablesQueryKey,
  useBulkCreateTimetableEntries, useCreateTimetableEntry, useCreateTimetableVersion,
  useDeleteTimetableEntry, useGetTimetable, useListTimetableEntries,
  usePublishTimetableVersion, useUpdateTimetableEntry, useValidateTimetableVersion,
} from '@/lib/api/generated/endpoints/timetable-controller/timetable-controller'
import { useListAssignedSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useListTimetablePeriods } from '@/lib/api/generated/endpoints/timetable-period-controller/timetable-period-controller'
import { useListVenues } from '@/lib/api/generated/endpoints/venue-controller/venue-controller'
import type {
  ScheduleValidationResponse, TimetableEntryResponse, TimetableVersionResponse,
} from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Combobox, Select } from '@/components/ui/controls'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const entrySchema = z.object({
  subjectId: z.string().min(1, 'Choose a subject'),
  teacherId: z.string().min(1, 'Choose the teacher'),
  venueId: z.string().optional(),
  dayOfWeek: z.enum(DAYS),
  startPeriodId: z.string().min(1, 'Choose the starting period'),
  endPeriodId: z.string().min(1, 'Choose the ending period'),
})
type EntryValues = z.infer<typeof entrySchema>

interface PeriodOption { id?: string; name?: string; startTime?: string; endTime?: string; isBreak?: boolean }

function LessonDialog({ open, onOpenChange, timetableId, sectionId, periods, entry, onSaved }: {
  open: boolean
  onOpenChange: (o: boolean) => void
  timetableId: string
  sectionId: string
  periods: PeriodOption[]
  entry: TimetableEntryResponse | null
  onSaved: () => Promise<unknown>
}) {
  const run = useRun()
  const create = useCreateTimetableEntry()
  const bulk = useBulkCreateTimetableEntries()
  const update = useUpdateTimetableEntry()
  const subjects = useListAssignedSubjects(sectionId, { query: { enabled: open && !!sectionId } })
  const staff = useStaffOptions(open)
  const venues = useListVenues({ includeInactive: false }, { query: { enabled: open } })
  const [days, setDays] = useState<Day[]>(['MONDAY'])
  const [bulkMode, setBulkMode] = useState(false)
  const subjectOptions = useMemo(() => (subjects.data ?? [])
    .filter((s) => s.subjectId)
    .map((s) => ({ value: s.subjectId!, label: s.subjectName ?? 'Subject', hint: s.teacherName ? `Taught by ${s.teacherName}` : undefined })), [subjects.data])
  const { register, control, handleSubmit, reset, watch, setValue, formState: { errors, isSubmitting } } = useForm<EntryValues>({
    resolver: zodResolver(entrySchema),
    defaultValues: { subjectId: '', teacherId: '', venueId: '', dayOfWeek: 'MONDAY', startPeriodId: '', endPeriodId: '' },
  })
  const subjectId = watch('subjectId')
  const startPeriodId = watch('startPeriodId')

  useEffect(() => {
    if (!open) return
    setBulkMode(false)
    setDays([(entry?.dayOfWeek as Day) ?? 'MONDAY'])
    reset({
      subjectId: entry?.subjectId ?? '',
      teacherId: entry?.teacherId ?? '',
      venueId: entry?.venueId ?? '',
      dayOfWeek: (entry?.dayOfWeek as Day) ?? 'MONDAY',
      startPeriodId: entry?.startPeriodId ?? '',
      endPeriodId: entry?.endPeriodId ?? '',
    })
  }, [open, entry, reset])

  // Choosing a subject defaults the teacher to the section's assigned teacher.
  useEffect(() => {
    if (!open || entry || !subjectId) return
    const assigned = (subjects.data ?? []).find((s) => s.subjectId === subjectId)
    if (assigned?.teacherId) setValue('teacherId', assigned.teacherId)
  }, [open, entry, subjectId, subjects.data, setValue])

  // Keep the end period at or after the start period.
  useEffect(() => {
    const start = watch('startPeriodId')
    const end = watch('endPeriodId')
    if (!start) return
    const startIndex = periods.findIndex((p) => p.id === start)
    const endIndex = periods.findIndex((p) => p.id === end)
    if (startIndex >= 0 && endIndex < startIndex) setValue('endPeriodId', start)
  }, [startPeriodId, periods, setValue, watch])

  const submit = handleSubmit(async (values) => {
    if (entry?.id) {
      const ok = await run(async () => {
        await update.mutateAsync({ timetableId, entryId: entry.id!, data: { ...values, classSectionId: sectionId, dayOfWeek: values.dayOfWeek as never } })
        await onSaved()
      }, 'Lesson saved.')
      if (ok) onOpenChange(false)
      return
    }
    const payload = { ...values, classSectionId: sectionId, venueId: values.venueId || undefined }
    const chosenDays = bulkMode ? days : [values.dayOfWeek]
    if (chosenDays.length === 0) { run(async () => { throw new Error('Choose at least one day.') }); return }
    const ok = await run(async () => {
      if (chosenDays.length === 1) {
        await create.mutateAsync({ timetableId, data: { ...payload, dayOfWeek: chosenDays[0] as never } })
      } else {
        await bulk.mutateAsync({ timetableId, data: { entries: chosenDays.map((day) => ({ ...payload, dayOfWeek: day as never })) } })
      }
      await onSaved()
    }, chosenDays.length > 1 ? `${chosenDays.length} lessons added.` : 'Lesson added.')
    if (ok) onOpenChange(false)
  })

  const periodChoices = periods.filter((p) => p.id && !p.isBreak)
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={entry ? 'Edit lesson' : 'Add a lesson'} description={entry ? 'Changes apply to the open draft only.' : 'Pick a subject and period. Use several days to schedule the same lesson across the week.'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="lesson-form" type="submit" loading={isSubmitting}>{entry ? 'Save lesson' : 'Add lesson'}</Button></>}>
      <form id="lesson-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="les-subject" label="Subject" required error={errors.subjectId?.message}>
            {(a) => <Controller control={control} name="subjectId" render={({ field }) => <Combobox {...a} value={field.value} onChange={field.onChange} loading={subjects.isPending} options={subjectOptions} placeholder="Search subjects…" />} />}
          </Field>
          <Field id="les-teacher" label="Teacher" required error={errors.teacherId?.message} hint={staff.unavailable ? "You can't see the staff list." : undefined}>
            {(a) => <Controller control={control} name="teacherId" render={({ field }) => <Combobox {...a} value={field.value} onChange={field.onChange} options={staff.options} loading={staff.loading} disabled={staff.unavailable} placeholder="Search staff…" />} />}
          </Field>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="les-start" label="From period" required error={errors.startPeriodId?.message}>
            {(a) => <Select {...a} {...register('startPeriodId')}>{periodChoices.map((p) => <option key={p.id} value={p.id}>{p.name ?? 'Period'} ({clock(p.startTime)})</option>)}</Select>}
          </Field>
          <Field id="les-end" label="To period" required error={errors.endPeriodId?.message} hint="Choose the same period for a single lesson, or a later one for a double period.">
            {(a) => <Select {...a} {...register('endPeriodId')}>{periodChoices.map((p) => <option key={p.id} value={p.id}>{p.name ?? 'Period'} ({clock(p.endTime)})</option>)}</Select>}
          </Field>
        </div>
        <Field id="les-venue" label="Room" hint="Optional. Only rooms set up for this branch are offered.">
          {(a) => <Controller control={control} name="venueId" render={({ field }) => <Combobox {...a} value={field.value ?? ''} onChange={field.onChange} loading={venues.isPending} options={(venues.data ?? []).filter((v) => v.id && v.isActive !== false).map((v) => ({ value: v.id!, label: v.name ?? 'Room', hint: label(v.venueType) }))} clearable placeholder="No room" />} />}
        </Field>

        {entry ? (
          <Field id="les-day" label="Day" required>{(a) => <Select {...a} {...register('dayOfWeek')}>{DAYS.map((d) => <option key={d} value={d}>{label(d)}</option>)}</Select>}</Field>
        ) : (
          <div className="space-y-2">
            <div className="flex items-center justify-between gap-2">
              <p className="text-sm font-medium text-ink">Day</p>
              <label className="flex items-center gap-2 text-sm text-ink-2"><input type="checkbox" checked={bulkMode} onChange={(e) => setBulkMode(e.target.checked)} className="h-4 w-4 rounded border-line" />Several days</label>
            </div>
            {bulkMode ? (
              <div className="flex flex-wrap gap-2">
                {SCHOOL_DAYS.map((day) => {
                  const checked = days.includes(day)
                  return (
                    <label key={day} className="flex cursor-pointer items-center gap-1.5 rounded-lg border border-line px-2.5 py-1.5 text-sm text-ink">
                      <input type="checkbox" checked={checked} onChange={(e) => setDays(e.target.checked ? [...days, day] : days.filter((d) => d !== day))} className="h-4 w-4 rounded border-line" />
                      {label(day)}
                    </label>
                  )
                })}
              </div>
            ) : (
              <Field id="les-day" label="Day" required>{(a) => <Select {...a} {...register('dayOfWeek')}>{DAYS.map((d) => <option key={d} value={d}>{label(d)}</option>)}</Select>}</Field>
            )}
            {bulkMode && <p className="text-xs text-ink-3">{days.length} lesson{days.length === 1 ? '' : 's'} will be added.</p>}
          </div>
        )}
      </form>
    </Modal>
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
        <ul className="mt-3 space-y-1.5 text-sm text-danger">
          {(result.errors ?? []).map((e, i) => <li key={`${e.code}-${i}`}><span className="font-medium">{label(e.code)}</span>{e.message ? ` — ${e.message}` : ''}</li>)}
        </ul>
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

export function TimetableDetailPage() {
  const { timetableId } = useParams({ strict: false }) as { timetableId: string }
  const slug = useAuth((s) => s.tenantSlug)!
  const { has } = usePermissions()
  const run = useRun()
  const refresh = useRefresh()
  const detail = useGetTimetable(timetableId)
  const { sections } = useSectionOptions()
  const allPeriods = useListTimetablePeriods({ includeInactive: false })
  const [versionId, setVersionId] = useState('')
  const [sectionId, setSectionId] = useState('')
  const [validation, setValidation] = useState<ScheduleValidationResponse | null>(null)
  const [lessonOpen, setLessonOpen] = useState(false)
  const [editing, setEditing] = useState<TimetableEntryResponse | null>(null)
  const [toDelete, setToDelete] = useState<TimetableEntryResponse | null>(null)
  const [publishOpen, setPublishOpen] = useState(false)
  const versions = detail.data?.versions ?? []
  const timetable = detail.data?.timetable
  const selectedVersion = versions.find((v) => v.id === versionId)
  const entriesQuery = useListTimetableEntries(timetableId, { versionId: versionId || undefined }, { query: { enabled: !!versionId } })
  const createVersion = useCreateTimetableVersion()
  const validate = useValidateTimetableVersion()
  const publish = usePublishTimetableVersion()
  const removeEntry = useDeleteTimetableEntry()

  useEffect(() => {
    if (versionId || versions.length === 0) return
    setVersionId(timetable?.draftVersionId ?? timetable?.activeVersionId ?? versions[0].id ?? '')
  }, [versionId, versions, timetable?.draftVersionId, timetable?.activeVersionId])

  const entries = entriesQuery.data?.entries ?? []
  useEffect(() => {
    if (sectionId || sections.length === 0) return
    const first = entries.find((e) => e.classSectionId)?.classSectionId ?? sections[0].id
    if (first) setSectionId(first)
  }, [sectionId, entries, sections])

  const snapshot = useMemo(() => periodsFromSnapshot(selectedVersion?.periodSnapshot), [selectedVersion?.periodSnapshot])
  const periods: PeriodOption[] = useMemo(() => snapshot.length > 0 ? snapshot : (allPeriods.data ?? []).filter((p) => p.isActive !== false).map((p) => ({ id: p.id, name: p.name, startTime: p.startTime, endTime: p.endTime, isBreak: p.isBreak })), [snapshot, allPeriods.data])
  const sectionEntries = entries.filter((e) => e.classSectionId === sectionId)
  const sectionName = sections.find((s) => s.id === sectionId)?.name
  const editable = selectedVersion?.status === 'DRAFT' && has('TIMETABLE_UPDATE')

  const reload = async () => {
    await refresh(getGetTimetableQueryKey(timetableId), getListTimetableEntriesQueryKey(timetableId, { versionId: versionId || undefined }), getListTimetablesQueryKey())
  }

  if (detail.isError) return <><BackLink slug={slug} /><ErrorState error={detail.error} onRetry={() => detail.refetch()} /></>

  const versionColumns = versions

  return (
    <>
      <BackLink slug={slug} />
      <PageHeader title={timetable?.name ?? 'Timetable'} description={timetable ? `${timetable.academicSessionName ?? '-'} · ${timetable.termName ?? '-'} · lessons are edited in a draft and published as a fixed version.` : undefined}
        actions={
          <div className="flex flex-wrap gap-2">
            {editable && <Button variant="secondary" onClick={() => { setEditing(null); setLessonOpen(true) }} disabled={!sectionId}><Plus className="h-4 w-4" aria-hidden />Add lesson</Button>}
            {has('TIMETABLE_VIEW') && versionId && <Button variant="secondary" loading={validate.isPending} onClick={async () => {
              const result = await run(async () => { const r = await validate.mutateAsync({ timetableId, versionId }); setValidation(r); return r }, 'Validation finished.')
              if (!result) setValidation(null)
            }}><ShieldCheck className="h-4 w-4" aria-hidden />Validate</Button>}
            {has('TIMETABLE_PUBLISH') && selectedVersion?.status === 'DRAFT' && <Button onClick={() => setPublishOpen(true)}>Publish version {selectedVersion.versionNumber}</Button>}
          </div>
        } />

      <Card className="mb-5 p-4">
        <div className="flex flex-wrap items-end gap-3">
          <div className="w-56">
            <label htmlFor="tt-version" className="mb-1 block text-xs font-medium text-ink-2">Version</label>
            <Select id="tt-version" value={versionId} onChange={(e) => { setVersionId(e.target.value); setValidation(null) }}>
              <option value="">Choose a version</option>
              {versionColumns.map((v) => <option key={v.id} value={v.id}>Version {v.versionNumber} · {label(v.status)}</option>)}
            </Select>
          </div>
          <div className="w-56">
            <label htmlFor="tt-section" className="mb-1 block text-xs font-medium text-ink-2">Class section</label>
            <Select id="tt-section" value={sectionId} onChange={(e) => setSectionId(e.target.value)}>
              {sections.filter((s) => s.id).map((s) => <option key={s.id} value={s.id}>{s.className ? `${s.className} ${s.name}` : s.name}</option>)}
            </Select>
          </div>
          <div className="flex items-center gap-2 pb-0.5">
            {selectedVersion && <Badge tone={statusTone(selectedVersion.status)}>{label(selectedVersion.status)}</Badge>}
            {selectedVersion?.publishedAt && <span className="text-xs text-ink-3">Published {prettyDateTime(selectedVersion.publishedAt)}{selectedVersion.publishedByName ? ` by ${selectedVersion.publishedByName}` : ''}</span>}
          </div>
          <div className="ml-auto flex gap-2">
            {has('TIMETABLE_UPDATE') && !timetable?.draftVersionId && <Button variant="secondary" size="sm" loading={createVersion.isPending} onClick={async () => {
              let createdVersionId = ''
              const ok = await run(async () => {
                const created = await createVersion.mutateAsync({ timetableId })
                createdVersionId = created.version?.id ?? ''
                await reload()
              }, 'New draft version created.')
              if (ok && createdVersionId) setVersionId(createdVersionId)
            }}><Plus className="h-4 w-4" aria-hidden />New draft</Button>}
            <Link to={`/${slug}/academics/timetable-periods` as never} className="inline-flex h-9 items-center rounded-lg border border-line px-3 text-sm font-medium text-ink hover:bg-surface-2">Periods</Link>
          </div>
        </div>
      </Card>

      {validation && <ValidationPanel result={validation} />}

      {entriesQuery.isError ? <div className="mt-4"><ErrorState error={entriesQuery.error} onRetry={() => entriesQuery.refetch()} /></div>
        : !versionId ? <EmptyState title="No version yet" description="Create a draft version to start adding lessons." />
        : entriesQuery.isPending ? <Skeleton className="mt-4 h-72" />
        : sectionEntries.length === 0 && entries.length === 0 ? <div className="mt-4"><EmptyState title="This version has no lessons yet" description={editable ? 'Add the first lesson to the draft.' : 'Publish a version with lessons to see them here.'} action={editable ? <Button onClick={() => { setEditing(null); setLessonOpen(true) }}>Add a lesson</Button> : undefined} /></div>
        : (
          <>
            <div className="mt-4 mb-2 flex flex-wrap items-center justify-between gap-2">
              <p className="text-sm text-ink-2">{sectionName ?? 'Class section'} · {sectionEntries.length} lesson{sectionEntries.length === 1 ? '' : 's'} in this version{entries.length !== sectionEntries.length ? ` · ${entries.length} in the whole version` : ''}</p>
              {!editable && selectedVersion?.status === 'PUBLISHED' && <p className="text-xs text-ink-3">Published versions are read-only. Create a new draft to change them.</p>}
            </div>
            <WeeklyGrid
              periods={periods}
              entries={sectionEntries}
              onEntryClick={(entry) => { if (!editable) return; setEditing(entry); setLessonOpen(true) }}
              emptyText="No periods are set up for this branch yet. Add periods first."
            />
            {editable && sectionEntries.length > 0 && (
              <Card className="mt-4 divide-y divide-line">
                {sectionEntries.map((entry) => (
                  <div key={entry.id} className="flex items-center justify-between gap-3 px-4 py-3">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-ink">{entry.subjectName ?? 'Lesson'} · {label(entry.dayOfWeek)} · {entry.startPeriodName ?? ''}{entry.endPeriodId !== entry.startPeriodId ? `–${entry.endPeriodName ?? ''}` : ''}</p>
                      <p className="truncate text-xs text-ink-3">{[entry.teacherName, entry.venueName].filter(Boolean).join(' · ') || 'No teacher or room'}</p>
                    </div>
                    <RowMenu label={entry.subjectName ?? 'lesson'} actions={[
                      { label: 'Edit lesson', onSelect: () => { setEditing(entry); setLessonOpen(true) } },
                      { label: 'Remove lesson', danger: true, separatorBefore: true, onSelect: () => setToDelete(entry) },
                    ]} />
                  </div>
                ))}
              </Card>
            )}
          </>
        )}

      {versions.length > 0 && (
        <Card className="mt-6 overflow-hidden">
          <div className="border-b border-line bg-surface-2 px-4 py-3 text-xs font-medium uppercase tracking-wide text-ink-3">Version history</div>
          <ul className="divide-y divide-line">
            {versions.map((v: TimetableVersionResponse) => (
              <li key={v.id} className="flex flex-wrap items-center justify-between gap-3 px-4 py-3 text-sm">
                <span className="font-medium text-ink">Version {v.versionNumber}</span>
                <Badge tone={statusTone(v.status)}>{label(v.status)}</Badge>
                <span className="text-ink-2">{v.entryCount ?? 0} lessons</span>
                <span className="text-xs text-ink-3">{v.publishedAt ? `Published ${prettyDateTime(v.publishedAt)}` : v.validatedAt ? `Validated ${prettyDateTime(v.validatedAt)}` : `Created ${prettyDateTime(v.createdAt)}`}</span>
                <Button variant="secondary" size="sm" onClick={() => { setVersionId(v.id ?? ''); setValidation(null) }}>View</Button>
              </li>
            ))}
          </ul>
        </Card>
      )}

      <LessonDialog
        open={lessonOpen} onOpenChange={(o) => { setLessonOpen(o); if (!o) setEditing(null) }}
        timetableId={timetableId} sectionId={sectionId} periods={periods} entry={editing} onSaved={reload}
      />
      <ConfirmDialog
        open={!!toDelete} onOpenChange={(o) => !o && setToDelete(null)} danger
        title="Remove this lesson?" description="It will be removed from the open draft. A published version is never changed."
        confirmLabel="Remove lesson"
        onConfirm={async () => {
          if (!toDelete?.id) return
          await run(async () => { await removeEntry.mutateAsync({ timetableId, entryId: toDelete.id! }); await reload() }, 'Lesson removed.')
        }}
      />
      <ConfirmDialog
        open={publishOpen} onOpenChange={setPublishOpen}
        title={`Publish version ${selectedVersion?.versionNumber ?? ''}?`}
        description="The version is validated first. Once published it becomes the timetable everyone sees and can no longer be edited. Any earlier published version is kept as history."
        confirmLabel="Validate and publish"
        onConfirm={async () => {
          if (!versionId) return
          await run(async () => { await publish.mutateAsync({ timetableId, versionId }); await reload(); setValidation(null) }, 'Timetable published.')
        }}
      />
    </>
  )
}

function BackLink({ slug }: { slug: string }) {
  return <Link to={`/${slug}/academics/timetables` as never} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />All timetables</Link>
}
