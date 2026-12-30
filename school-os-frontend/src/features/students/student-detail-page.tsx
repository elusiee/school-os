import { useMemo, useState } from 'react'
import { Link, useParams } from '@tanstack/react-router'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { ArrowLeft, ArrowRightLeft, Pencil } from 'lucide-react'
import { editSchema, type EditValues } from './schemas'
import { ENROLLMENT_STATUSES, EnrollmentBadge, statusLabel } from './status'
import { useSectionOptions } from '@/features/academics/options'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useToasts } from '@/stores/toast'
import { normalizeError } from '@/lib/api/errors'
import { fullName } from '@/lib/format'
import { getGetProfileQueryKey, getReadHistoryLogsQueryKey, useExecuteClassTransfer, useGetProfile, useReadHistoryLogs, useUpdateProfile } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { Modal } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Combobox, Segmented, Select, Tabs } from '@/components/ui/controls'
import { DataTable, type Column } from '@/components/ui/data-table'
import { CustomFieldsSection, useCustomFields } from '@/features/forms/custom-fields-section'
import { StudentIdCardTools } from './student-id-card-tools'
import { StudentPickupRequirement } from './student-pickup-requirement'
import { EmptyState, ErrorState } from '@/components/ui/states'
import type { StudentEnrollmentHistoryResponse as StudentEnrollmentHistory, StudentProfileResponse as StudentProfile } from '@/lib/api/generated/model'

type Tab = 'profile' | 'history'

function Detail({ label, children }: { label: string; children: React.ReactNode }) {
  return <div><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</dt><dd className="mt-0.5 text-sm text-ink">{children}</dd></div>
}

export function StudentDetailPage() {
  const { studentId } = useParams({ strict: false }) as { studentId: string }
  const slug = useAuth((s) => s.tenantSlug)!
  const { has } = usePermissions()
  const { date, dateTime } = useLocale()
  const [tab, setTab] = useState<Tab>('profile')
  const [editOpen, setEditOpen] = useState(false)
  const [transferOpen, setTransferOpen] = useState(false)
  const profile = useGetProfile(studentId)
  const history = useReadHistoryLogs(studentId)
  const s = profile.data

  const log = useMemo(() => [...(history.data ?? [])].sort((a, b) => (b.transferredAt ?? '').localeCompare(a.transferredAt ?? '')), [history.data])
  const current = log[0]
  const columns: Column<StudentEnrollmentHistory>[] = [
    { header: 'Date', primary: true, cell: (h) => dateTime(h.transferredAt) },
    { header: 'Class section', cell: (h) => h.classSection?.name ?? '-' },
    { header: 'Session', cell: (h) => h.academicSession?.name ?? '-' },
  ]

  if (profile.isError) return <><BackLink slug={slug} /><ErrorState error={profile.error} onRetry={() => profile.refetch()} /></>
  return (
    <>
      <BackLink slug={slug} />
      <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0">
          {profile.isPending ? <Skeleton className="h-8 w-64" /> : <h1 className="truncate text-2xl font-semibold tracking-tight text-ink">{fullName(s)}</h1>}
          <div className="mt-2 flex flex-wrap items-center gap-2 text-sm text-ink-2">
            {s && <><span className="font-mono">{s.admissionNumber}</span><span aria-hidden>·</span><EnrollmentBadge status={s.enrollmentStatus} />{current?.classSection?.name && <><span aria-hidden>·</span><span>{current.classSection.name}</span></>}</>}
          </div>
        </div>
        {s && (
          <div className="flex gap-2">
            {has('STUDENT_UPDATE') && has('STUDENT_CREATE') && <Button variant="secondary" onClick={() => setTransferOpen(true)}><ArrowRightLeft className="h-4 w-4" aria-hidden />Transfer</Button>}
            {has('STUDENT_UPDATE') && <Button onClick={() => setEditOpen(true)}><Pencil className="h-4 w-4" aria-hidden />Edit</Button>}
          </div>
        )}
      </div>

      <Tabs label="Student sections" value={tab} onChange={setTab} tabs={[{ value: 'profile', label: 'Profile' }, { value: 'history', label: 'Class history' }]} />

      {tab === 'profile' && (
        <Card className="p-5">
          {profile.isPending ? <div className="grid gap-4 sm:grid-cols-2">{Array.from({ length: 6 }, (_, i) => <Skeleton key={i} className="h-10" />)}</div> : (
            <dl className="grid gap-x-8 gap-y-5 sm:grid-cols-2">
              <Detail label="First name">{s?.firstName ?? '-'}</Detail>
              <Detail label="Last name">{s?.lastName ?? '-'}</Detail>
              <Detail label="Other names">{s?.otherNames || '-'}</Detail>
              <Detail label="Gender">{s?.gender ? statusLabel(s.gender) : '-'}</Detail>
              <Detail label="Date of birth">{date(s?.dateOfBirth)}</Detail>
              <Detail label="Admission date">{date(s?.admissionDate)}</Detail>
              <Detail label="Admission number"><span className="font-mono">{s?.admissionNumber}</span></Detail>
              <Detail label="Enrollment status"><EnrollmentBadge status={s?.enrollmentStatus} /></Detail>
            </dl>
          )}
        </Card>
      )}

      {tab === 'profile' && s && has('GATE_STUDENT_DISMISSAL_MANAGE') && (
        <StudentPickupRequirement studentId={studentId} />
      )}

      {tab === 'profile' && s && <div className="mt-4"><StudentIdCardTools student={{ ...s, id: studentId }} canManage={has('STUDENT_UPDATE')} canUploadPhoto={has('ASSET_UPLOAD')} /></div>}

      {tab === 'history' && (history.isError ? <ErrorState error={history.error} onRetry={() => history.refetch()} />
        : !history.isPending && log.length === 0 ? <EmptyState title="No class history yet" description="Placements and transfers will be listed here." />
        : <DataTable columns={columns} rows={log} rowKey={(h) => h.id ?? `${h.transferredAt}`} loading={history.isPending} />)}

      {s && <EditDialog open={editOpen} onOpenChange={setEditOpen} studentId={studentId} initial={s} />}
      {s && <TransferDialog open={transferOpen} onOpenChange={setTransferOpen} studentId={studentId} name={fullName(s)} currentSection={current?.classSection?.name} />}
    </>
  )
}

function BackLink({ slug }: { slug: string }) {
  return <Link to={`/${slug}/students` as never} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />All students</Link>
}

function EditDialog({ open, onOpenChange, studentId, initial }: { open: boolean; onOpenChange: (o: boolean) => void; studentId: string; initial: StudentProfile }) {
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)
  const update = useUpdateProfile()
  const cf = useCustomFields({ kind: 'student', open, mode: 'edit', saved: initial.customFields })
  const { register, control, handleSubmit, watch, formState: { errors, isSubmitting, isDirty } } = useForm<EditValues>({
    resolver: zodResolver(editSchema),
    values: { firstName: initial.firstName ?? '', lastName: initial.lastName ?? '', otherNames: initial.otherNames ?? '', gender: (initial.gender ?? 'OTHER') as EditValues['gender'], enrollmentStatus: (initial.enrollmentStatus ?? 'ACTIVE') as EditValues['enrollmentStatus'], suspendedDays: undefined },
  })
  const status = watch('enrollmentStatus')
  const submit = handleSubmit(async (v) => {
    if (!cf.validate()) return
    try {
      await update.mutateAsync({ studentId, data: { ...v, otherNames: v.otherNames || undefined, suspendedDays: v.enrollmentStatus === 'SUSPENDED' ? v.suspendedDays : undefined, customFields: cf.payload() } })
      await qc.invalidateQueries({ queryKey: getGetProfileQueryKey(studentId) })
      qc.invalidateQueries({ queryKey: ['/students'] })
      toast('Student updated.', 'ok')
      onOpenChange(false)
    } catch (e) { toast(cf.intercept(e).message, 'danger') }
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title="Edit student" description="Admission number and date of birth can't be changed here."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="edit-student" type="submit" loading={isSubmitting} disabled={!isDirty && cf.payload() === undefined}>Save changes</Button></>}>
      <form id="edit-student" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="e-first" label="First name" required error={errors.firstName?.message}>{(a) => <Input {...a} {...register('firstName')} />}</Field>
          <Field id="e-last" label="Last name" required error={errors.lastName?.message}>{(a) => <Input {...a} {...register('lastName')} />}</Field>
        </div>
        <Field id="e-other" label="Other names">{(a) => <Input {...a} {...register('otherNames')} />}</Field>
        <div className="space-y-1.5"><p className="text-sm font-medium text-ink">Gender</p><Controller control={control} name="gender" render={({ field }) => <Segmented label="Gender" value={field.value} onChange={field.onChange} options={[{ value: 'MALE', label: 'Male' }, { value: 'FEMALE', label: 'Female' }, { value: 'OTHER', label: 'Other' }]} />} /></div>
        <Field id="e-status" label="Enrollment status" required hint={status === 'EXPELLED' || status === 'WITHDRAWN' ? 'Make sure this is intended. It changes how the student appears across the school.' : undefined}>
          {(a) => <Select {...a} {...register('enrollmentStatus')}>{ENROLLMENT_STATUSES.map((x) => <option key={x} value={x}>{statusLabel(x)}</option>)}</Select>}
        </Field>
        {status === 'SUSPENDED' && <Field id="e-days" label="Days suspended" required error={errors.suspendedDays?.message}>{(a) => <Input {...a} type="number" min={1} max={365} step={1} inputMode="numeric" {...register('suspendedDays', { setValueAs: (v) => (v === '' || v === undefined ? undefined : Number(v)) })} />}</Field>}
        <CustomFieldsSection cf={cf} idPrefix="e-cf" />
      </form>
    </Modal>
  )
}

/** Two steps on purpose: choose, then review and confirm. */
function TransferDialog({ open, onOpenChange, studentId, name, currentSection }: { open: boolean; onOpenChange: (o: boolean) => void; studentId: string; name: string; currentSection?: string }) {
  const sections = useSectionOptions(open)
  const [target, setTarget] = useState('')
  const [review, setReview] = useState(false)
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)
  const transfer = useExecuteClassTransfer()
  const targetName = sections.options.find((o) => o.value === target)?.label
  const close = (o: boolean) => { if (!o) { setTarget(''); setReview(false) } onOpenChange(o) }
  const go = async () => {
    try {
      await transfer.mutateAsync({ studentId, data: { newClassSectionId: target } })
      await Promise.all([qc.invalidateQueries({ queryKey: getReadHistoryLogsQueryKey(studentId) }), qc.invalidateQueries({ queryKey: getGetProfileQueryKey(studentId) })])
      toast(`${name} was moved to ${targetName}.`, 'ok')
      close(false)
    } catch (e) { toast(normalizeError(e).message, 'danger'); setReview(false) }
  }
  return (
    <Modal open={open} onOpenChange={close} size="sm" title={review ? 'Confirm transfer' : 'Transfer student'} description={review ? undefined : `Move ${name} to a different class section.`}
      footer={review
        ? <><Button variant="secondary" onClick={() => setReview(false)} disabled={transfer.isPending}>Back</Button><Button onClick={go} loading={transfer.isPending}>Transfer student</Button></>
        : <><Button variant="secondary" onClick={() => close(false)}>Cancel</Button><Button onClick={() => setReview(true)} disabled={!target}>Review transfer</Button></>}>
      {review ? (
        <div className="space-y-3 text-sm text-ink-2">
          <p><span className="font-medium text-ink">{name}</span> will move{currentSection ? <> from <span className="font-medium text-ink">{currentSection}</span></> : ''} to <span className="font-medium text-ink">{targetName}</span>.</p>
          <p>The move is added to their class history.</p>
        </div>
      ) : (
        <Field id="t-section" label="New class section" required hint={currentSection ? `Currently in ${currentSection}` : undefined}>
          {(a) => <Combobox id={a.id} value={target} onChange={setTarget} options={sections.options.filter((o) => o.label !== currentSection)} loading={sections.loading} placeholder="Search class sections…" />}
        </Field>
      )}
    </Modal>
  )
}
