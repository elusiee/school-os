import { useEffect, useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus, Trash2 } from 'lucide-react'
import { sectionLabel, useSessionTerm, useStaffOptions } from './options'
import { humanizeKey } from '@/features/report-cards/model'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { getListClassesQueryKey, getListSectionsQueryKey, getListAssignedSubjectsQueryKey, useAssignSubjectTeacher, useUnassignSubjectTeacher, useCreateClass, useCreateSection, useDeleteClass, useDeleteSection, useListAssignedSubjects, useListClasses, useListSections, useListSubjects, usePatchClass, usePatchSection, useReactivateClass, useReactivateSection } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import type { ClassSectionResponse as ClassSection, ClassesResponse as Classes } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Combobox, Select, Tabs } from '@/components/ui/controls'
import { ArchivedToggle } from './archived-toggle'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const CATEGORIES = ['CRECHE', 'NURSERY', 'PRIMARY', 'JUNIOR_SECONDARY', 'SENIOR_SECONDARY'] as const
const catLabel = (c?: string) => (c ? humanizeKey(c) : '-')
const classSchema = z.object({ name: z.string().trim().min(1, 'Enter a class name, like JSS 1'), sectionCategory: z.enum(CATEGORIES, { message: 'Choose a level' }), sequence: z.number({ message: 'Enter a number' }).int().min(0, 'Use 0 or more') })
type ClassValues = z.infer<typeof classSchema>

function ClassDialog({ item, nextSequence, open, onOpenChange }: { item: Classes | null; nextSequence: number; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateClass(), patch = usePatchClass(), run = useRun(), refresh = useRefresh()
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<ClassValues>({ resolver: zodResolver(classSchema), defaultValues: { name: '', sectionCategory: 'PRIMARY', sequence: nextSequence } })
  useEffect(() => { if (open) reset({ name: item?.name ?? '', sectionCategory: (item?.sectionCategory as ClassValues['sectionCategory']) ?? 'PRIMARY', sequence: item?.sequence ?? nextSequence }) }, [open, item, nextSequence, reset])
  const submit = handleSubmit(async (v) => {
    const ok = await run(async () => {
      if (item?.id) await patch.mutateAsync({ classId: item.id, data: v })
      else await create.mutateAsync({ data: { name: v.name, sectionCategory: v.sectionCategory, sequence: v.sequence } })
      await refresh(getListClassesQueryKey())
    }, item ? 'Class saved.' : 'Class created.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="sm" title={item ? 'Edit class' : 'New class'} description="A year group, like JSS 1. Sections (JSS 1 A, B…) are added separately."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="class-form" type="submit" loading={isSubmitting}>{item ? 'Save class' : 'Create class'}</Button></>}>
      <form id="class-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="c-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-[1fr_7rem]">
          <Field id="c-cat" label="Level" required error={errors.sectionCategory?.message}>{(a) => <Select {...a} {...register('sectionCategory')}>{CATEGORIES.map((c) => <option key={c} value={c}>{catLabel(c)}</option>)}</Select>}</Field>
          <Field id="c-seq" label="Order" required hint="Where it sits in the list" error={errors.sequence?.message}>{(a) => <Input {...a} type="number" min={0} step={1} inputMode="numeric" {...register('sequence', { valueAsNumber: true })} />}</Field>
        </div>
      </form>
    </Modal>
  )
}

const sectionSchema = z.object({ name: z.string().trim().min(1, 'Enter a section name, like A'), classId: z.string().min(1, 'Choose a class'), academicSessionId: z.string().min(1, 'Choose a session'), capacity: z.number().int().min(1, 'Use 1 or more').optional().or(z.nan().transform(() => undefined)), classTeacherId: z.string().optional() })
type SectionValues = z.infer<typeof sectionSchema>

function SectionDialog({ item, open, onOpenChange }: { item: ClassSection | null; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateSection(), patch = usePatchSection(), run = useRun(), refresh = useRefresh()
  const classes = useListClasses(undefined, { query: { enabled: open && !item } })
  const st = useSessionTerm(open && !item)
  const staff = useStaffOptions(open)
  const { register, control, handleSubmit, reset, setValue, formState: { errors, isSubmitting } } = useForm<SectionValues>({ resolver: zodResolver(sectionSchema), defaultValues: { name: '', classId: '', academicSessionId: '', capacity: undefined, classTeacherId: '' } })
  useEffect(() => { if (open) reset({ name: item?.name ?? '', classId: item ? 'existing' : '', academicSessionId: item ? 'existing' : st.sessionId, capacity: item?.capacity ?? undefined, classTeacherId: '' }) }, [open, item]) // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => { if (!item && st.sessionId) setValue('academicSessionId', st.sessionId) }, [st.sessionId, item, setValue])
  const submit = handleSubmit(async (v) => {
    const ok = await run(async () => {
      if (item?.id) await patch.mutateAsync({ sectionId: item.id, data: { name: v.name, capacity: v.capacity, classTeacherId: v.classTeacherId || undefined } })
      else await create.mutateAsync({ data: { name: v.name, classId: v.classId, academicSessionId: v.academicSessionId, capacity: v.capacity, classTeacherId: v.classTeacherId || undefined } })
      await refresh(getListSectionsQueryKey())
    }, item ? 'Section saved.' : 'Section created.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={item ? 'Edit section' : 'New class section'} description={item ? `${[item.className, item.academicSessionName].filter(Boolean).join(' · ') || 'This section'}. The class and session can't be changed after it is created.` : 'A group of students who learn together, like JSS 1 A.'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="section-form" type="submit" loading={isSubmitting}>{item ? 'Save section' : 'Create section'}</Button></>}>
      <form id="section-form" onSubmit={submit} noValidate className="space-y-4">
        {!item && (
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="sec-class" label="Class" required error={errors.classId?.message}>{(a) => <Controller control={control} name="classId" render={({ field }) => <Combobox id={a.id} invalid={a['aria-invalid']} value={field.value} onChange={field.onChange} loading={classes.isPending} options={(classes.data ?? []).filter((c) => c.id && c.isActive !== false).sort((x, y) => (x.sequence ?? 0) - (y.sequence ?? 0)).map((c) => ({ value: c.id!, label: c.name ?? 'Class', hint: catLabel(c.sectionCategory) }))} placeholder="Choose a class…" />} />}</Field>
            <Field id="sec-session" label="Session" required error={errors.academicSessionId?.message}>{(a) => <Select {...a} value={st.sessionId} onChange={(e) => { st.setSessionId(e.target.value); setValue('academicSessionId', e.target.value) }}>{st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>
          </div>
        )}
        <div className="grid gap-4 sm:grid-cols-[1fr_8rem]">
          <Field id="sec-name" label="Section name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
          <Field id="sec-cap" label="Capacity" error={errors.capacity?.message}>{(a) => <Input {...a} type="number" min={1} step={1} inputMode="numeric" {...register('capacity', { setValueAs: (v) => (v === '' || v == null ? undefined : Number(v)) })} />}</Field>
        </div>
        <Field id="sec-teacher" label="Class teacher" hint={staff.unavailable ? "You can't see the staff list with your access." : item?.classTeacherName ? `Currently ${item.classTeacherName}. Choose someone only to change it.` : undefined}>
          {(a) => <Controller control={control} name="classTeacherId" render={({ field }) => <Combobox id={a.id} value={field.value ?? ''} onChange={field.onChange} options={staff.options} loading={staff.loading} disabled={staff.unavailable} clearable placeholder="Search staff…" />} />}
        </Field>
      </form>
    </Modal>
  )
}

function SubjectsDialog({ section, onClose }: { section: ClassSection | null; onClose: () => void }) {
  const { has } = usePermissions()
  const id = section?.id ?? ''
  const canManage = has('CURRICULUM_MANAGE') && has('CLASS_CREATE') // POST .../subjects needs both
  const assigned = useListAssignedSubjects(id, { query: { enabled: !!id && has('CURRICULUM_VIEW') } })
  const subjects = useListSubjects(undefined, { query: { enabled: !!id && canManage } })
  const staff = useStaffOptions(!!id && canManage)
  const assign = useAssignSubjectTeacher(), unassign = useUnassignSubjectTeacher(), run = useRun(), refresh = useRefresh()
  const [subjectId, setSubjectId] = useState('')
  const [teacherId, setTeacherId] = useState('')
  useEffect(() => { setSubjectId(''); setTeacherId('') }, [id])
  const taken = new Set((assigned.data ?? []).map((a) => a.subjectId))
  return (
    <Modal open={!!section} onOpenChange={(o) => !o && onClose()} title={`Subjects in ${section ? sectionLabel(section) : ''}`} description="Which subjects this section studies, and who teaches each." footer={<Button onClick={onClose}>Done</Button>}>
      <div className="space-y-5">
        {assigned.isError ? <ErrorState error={assigned.error} onRetry={() => assigned.refetch()} />
          : (assigned.data ?? []).length === 0 && !assigned.isPending ? <p className="rounded-lg bg-surface-2 p-3 text-sm text-ink-2">No subjects yet.</p>
          : <Card className="divide-y divide-line">{(assigned.data ?? []).map((a) => (
              <div key={a.id} className="flex items-center justify-between gap-3 px-4 py-3">
                <div className="min-w-0">
                  <p className="text-sm font-medium text-ink">{a.subjectName ?? 'Subject'}</p>
                  <p className="text-sm text-ink-2">{a.teacherName ? a.teacherName : <span className="text-ink-3">No teacher yet</span>}</p>
                </div>
                {canManage && a.subjectId && (
                  <Button size="sm" variant="ghost" className="shrink-0 text-danger hover:text-danger" aria-label={`Remove ${a.subjectName ?? 'subject'}`}
                    onClick={async () => { await run(async () => { await unassign.mutateAsync({ sectionId: id, subjectId: a.subjectId! }); await refresh(getListAssignedSubjectsQueryKey(id)) }, 'Subject removed.') }}
                    loading={unassign.isPending}>
                    <Trash2 className="h-4 w-4" aria-hidden />
                    Remove
                  </Button>
                )}
              </div>
            ))}</Card>}
        {canManage && (
          <div className="space-y-3 border-t border-line pt-4">
            <p className="text-sm font-semibold text-ink">Add a subject</p>
            <div className="grid gap-3 sm:grid-cols-2">
              <Field id="ss-subject" label="Subject">{(a) => <Combobox id={a.id} value={subjectId} onChange={setSubjectId} loading={subjects.isPending} options={(subjects.data ?? []).filter((s) => s.id && s.isActive !== false && !taken.has(s.id)).map((s) => ({ value: s.id!, label: s.name ?? 'Subject', hint: s.code }))} placeholder="Search subjects…" />}</Field>
              <Field id="ss-teacher" label="Teacher" hint={staff.unavailable ? "You can't see the staff list." : undefined}>{(a) => <Combobox id={a.id} value={teacherId} onChange={setTeacherId} options={staff.options} loading={staff.loading} disabled={staff.unavailable} clearable placeholder="Search staff…" />}</Field>
            </div>
            <Button size="sm" disabled={!subjectId} onClick={async () => { if (await run(async () => { await assign.mutateAsync({ sectionId: id, data: { subjectId, teacherId: teacherId || undefined } }); await refresh(getListAssignedSubjectsQueryKey(id)) }, 'Subject added.')) { setSubjectId(''); setTeacherId('') } }} loading={assign.isPending}><Plus className="h-4 w-4" aria-hidden />Add subject</Button>
          </div>
        )}
      </div>
    </Modal>
  )
}

export function ClassesPage() {
  const { has } = usePermissions()
  const run = useRun(), refresh = useRefresh()
  const [tab, setTab] = useState<'classes' | 'sections'>('classes')
  const [includeArchived, setIncludeArchived] = useState(false)
  const classes = useListClasses({ includeArchived }), sections = useListSections({ includeArchived })
  const delClass = useDeleteClass(), delSection = useDeleteSection()
  const reactivateClass = useReactivateClass(), reactivateSection = useReactivateSection()
  const [classDialog, setClassDialog] = useState<{ item: Classes | null } | null>(null)
  const [sectionDialog, setSectionDialog] = useState<{ item: ClassSection | null } | null>(null)
  const [subjectsFor, setSubjectsFor] = useState<ClassSection | null>(null)
  const [del, setDel] = useState<{ kind: 'class'; item: Classes } | { kind: 'section'; item: ClassSection } | null>(null)
  const classRows = [...(classes.data ?? [])].sort((a, b) => (a.sequence ?? 0) - (b.sequence ?? 0))
  const sectionRows = [...(sections.data ?? [])].sort((a, b) => (a.name ?? '').localeCompare(b.name ?? ''))

  const classColumns: Column<Classes>[] = [
    { header: 'Class', primary: true, cell: (c) => <span className="font-medium text-ink">{c.name}</span> },
    { header: 'Level', cell: (c) => catLabel(c.sectionCategory) },
    { header: 'Order', cell: (c) => <span className="tabular-nums">{c.sequence}</span> },
    { header: 'Status', cell: (c) => <Badge tone={c.isActive === false ? 'warn' : 'ok'}>{c.isActive === false ? 'Archived' : 'Active'}</Badge> },
    { header: '', className: 'w-10 text-right', cell: (c) => <RowMenu label={c.name ?? 'class'} actions={[
      { label: 'Edit class', hidden: !has('CLASS_UPDATE') || c.isActive === false, onSelect: () => setClassDialog({ item: c }) },
      { label: 'Reactivate class', hidden: !has('CLASS_UPDATE') || c.isActive !== false, onSelect: () => void run(async () => { await reactivateClass.mutateAsync({ classId: c.id! }); await refresh(getListClassesQueryKey()) }, 'Class reactivated.') },
      { label: 'Archive class', danger: true, separatorBefore: true, hidden: !has('CLASS_DELETE') || c.isActive === false, onSelect: () => setDel({ kind: 'class', item: c }) },
    ]} /> },
  ]
  const sectionColumns: Column<ClassSection>[] = [
    { header: 'Section', primary: true, cell: (s) => <div><p className="font-medium text-ink">{sectionLabel(s)}</p>{s.academicSessionName && <p className="text-xs text-ink-3">{s.academicSessionName}</p>}</div> },
    { header: 'Class teacher', cell: (s) => s.classTeacherName || <span className="text-ink-3">Not assigned</span> },
    { header: 'Capacity', cell: (s) => (s.capacity ? <span className="tabular-nums">{s.capacity}</span> : '-') },
    { header: 'Status', cell: (s) => <Badge tone={s.isActive === false ? 'warn' : 'ok'}>{s.isActive === false ? 'Archived' : 'Active'}</Badge> },
    { header: '', className: 'w-10 text-right', cell: (s) => <RowMenu label={sectionLabel(s)} actions={[
      { label: 'Subjects & teachers', hidden: !has('CURRICULUM_VIEW') || s.isActive === false, onSelect: () => setSubjectsFor(s) },
      { label: 'Edit section', hidden: !(has('CLASS_SECTION_UPDATE') && has('CLASS_UPDATE')) || s.isActive === false, onSelect: () => setSectionDialog({ item: s }) },
      { label: 'Reactivate section', hidden: !has('CLASS_SECTION_UPDATE') || s.isActive !== false, onSelect: () => void run(async () => { await reactivateSection.mutateAsync({ sectionId: s.id! }); await refresh(getListSectionsQueryKey()) }, 'Section reactivated.') },
      { label: 'Archive section', danger: true, separatorBefore: true, hidden: !has('CLASS_SECTION_DELETE') || s.isActive === false, onSelect: () => setDel({ kind: 'section', item: s }) },
    ]} /> },
  ]
  const view = tab === 'classes' ? classes : sections

  return (
    <>
      <PageHeader title="Classes & sections" description="Year groups, and the sections students are placed in."
        actions={tab === 'classes' ? (has('CLASS_CREATE') ? <Button onClick={() => setClassDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New class</Button> : undefined) : ((has('CLASS_SECTION_CREATE') && has('CLASS_CREATE')) ? <Button onClick={() => setSectionDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New section</Button> : undefined)} />
      <div className="flex flex-wrap items-center justify-between gap-4">
        <Tabs label="Classes and sections" value={tab} onChange={setTab} tabs={[{ value: 'classes', label: 'Classes' }, { value: 'sections', label: 'Sections' }]} />
        <ArchivedToggle checked={includeArchived} onChange={setIncludeArchived} id="classes-show-archived" />
      </div>
      {view.isError ? <ErrorState error={view.error} onRetry={() => view.refetch()} />
        : tab === 'classes'
          ? (!classes.isPending && classRows.length === 0 ? <EmptyState title="No classes yet" description="Add the year groups your school has, like JSS 1." /> : <DataTable columns={classColumns} rows={classRows} rowKey={(c) => c.id ?? ''} loading={classes.isPending} />)
          : (!sections.isPending && sectionRows.length === 0 ? <EmptyState title="No sections yet" description="Add a class first, then create sections inside it." /> : <DataTable columns={sectionColumns} rows={sectionRows} rowKey={(s) => s.id ?? ''} loading={sections.isPending} />)}
      {tab === 'sections' && sectionRows.length > 0 && sectionRows.every((r) => !r.className) && <p className="mt-3 text-xs text-ink-3">This server doesn't say which class or session each section belongs to yet, so they are listed by name only.</p>}

      <ClassDialog item={classDialog?.item ?? null} nextSequence={(classRows.at(-1)?.sequence ?? 0) + 1} open={!!classDialog} onOpenChange={(o) => !o && setClassDialog(null)} />
      <SectionDialog item={sectionDialog?.item ?? null} open={!!sectionDialog} onOpenChange={(o) => !o && setSectionDialog(null)} />
      <SubjectsDialog section={subjectsFor} onClose={() => setSubjectsFor(null)} />
      <ConfirmDialog open={!!del} onOpenChange={(o) => !o && setDel(null)} danger title={`Archive ${del ? (del.kind === 'section' ? sectionLabel(del.item) : del.item.name) : ''}?`} confirmLabel={del?.kind === 'class' ? 'Archive class' : 'Archive section'}
        description={del?.kind === 'class' ? 'It will be hidden from lists and pickers. Students, sections and history that already use it stay as they are.' : 'It will be hidden from lists and pickers. Students and history that already use it stay as they are.'}
        onConfirm={async () => { if (!del?.item.id) return; await run(async () => { if (del.kind === 'class') await delClass.mutateAsync({ classId: del.item.id! }); else await delSection.mutateAsync({ sectionId: del.item.id! }); await refresh(getListClassesQueryKey(), getListSectionsQueryKey()) }, del.kind === 'class' ? 'Class archived.' : 'Section archived.') }} />
    </>
  )
}
