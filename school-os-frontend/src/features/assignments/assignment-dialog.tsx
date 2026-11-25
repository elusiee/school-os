import { useEffect, useMemo, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus, Paperclip, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Field, Input, Textarea, Badge } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useSectionOptions, useSessionTerm } from '@/features/academics/options'
import { StudentPicker } from '@/features/shared/student-picker'
import { useListClasses } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useListSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useGetCampuses } from '@/lib/api/generated/endpoints/branch-controller/branch-controller'
import { useListAsset } from '@/lib/api/generated/endpoints/asset-controller/asset-controller'
import {
  ASSIGNMENT_AUDIENCES, ASSIGNMENT_TYPES, audienceLabel, typeLabel,
  type AssignmentAudience, type AssignmentDetail, type AssignmentFormValues,
} from '@/lib/api/assignments'

const schema = z.object({
  title: z.string().trim().min(1, 'Give the assignment a title'),
  description: z.string().optional(),
  assignmentType: z.enum(ASSIGNMENT_TYPES),
  audience: z.enum(ASSIGNMENT_AUDIENCES),
  branchId: z.string().optional(),
  classId: z.string().optional(),
  classSectionIds: z.array(z.string()).optional(),
  subjectId: z.string().optional(),
  studentIds: z.array(z.string()).optional(),
  academicSessionId: z.string().min(1, 'Choose an academic session'),
  assignedDate: z.string().min(1, 'Choose the assigned date'),
  dueDate: z.string().optional(),
  allottedMarks: z.string().optional(),
  attachmentAssetIds: z.array(z.string()).optional(),
})
type Values = z.infer<typeof schema>

function AssetPicker({ value, onChange }: { value: string[]; onChange: (ids: string[]) => void }) {
  const [open, setOpen] = useState(false)
  const [q, setQ] = useState('')
  const list = useListAsset({ pageable: { page: 0, size: 50 }, ...(q ? { q } : {}) }, { query: { enabled: open, retry: false } })
  const names = useMemo(() => new Map((list.data?.content ?? []).map((a) => [a.id!, a.name ?? a.fileName ?? 'File'])), [list.data])
  const rows = (list.data?.content ?? []).filter((a) => a.id)
  return (
    <div>
      <div className="flex flex-wrap gap-2">
        {value.map((id) => (
          <Badge key={id} tone="brand" className="gap-1">
            {names.get(id) ?? id.slice(0, 8)}
            <button type="button" aria-label="Remove attachment" onClick={() => onChange(value.filter((x) => x !== id))}><X className="h-3 w-3" /></button>
          </Badge>
        ))}
        <Button type="button" variant="secondary" size="sm" onClick={() => setOpen(true)}><Paperclip className="h-4 w-4" aria-hidden />Attach a file</Button>
      </div>
      <Modal open={open} onOpenChange={setOpen} title="Attach a school file" size="lg"
        description="Files are stored privately in your school's Files library. Upload a file there first, then choose it here."
        footer={<Button onClick={() => setOpen(false)}>Done</Button>}>
        <Field id="asset-search" label="Search files">{(a) => <Input {...a} value={q} onChange={(e) => setQ(e.target.value)} placeholder="File name" />}</Field>
        <div className="mt-3 max-h-72 space-y-2 overflow-y-auto">
          {rows.length === 0 && <p className="text-sm text-ink-3">No files found.</p>}
          {rows.map((a) => {
            const chosen = value.includes(a.id!)
            return (
              <label key={a.id} className="flex cursor-pointer items-center justify-between gap-3 rounded-lg border border-line px-3 py-2 text-sm">
                <span className="min-w-0 truncate">{a.name ?? a.fileName}</span>
                <Button type="button" size="sm" variant={chosen ? 'secondary' : 'primary'} onClick={() => onChange(chosen ? value.filter((x) => x !== a.id) : [...value, a.id!])}>
                  {chosen ? 'Remove' : 'Choose'}
                </Button>
              </label>
            )
          })}
        </div>
      </Modal>
    </div>
  )
}

export function AssignmentDialog({ item, open, onOpenChange, onSave }: {
  item: AssignmentDetail | null
  open: boolean
  onOpenChange: (open: boolean) => void
  onSave: (values: AssignmentFormValues) => Promise<boolean>
}) {
  const { has } = usePermissions()
  const { sessionId, sessionOptions, loading: sessionsLoading } = useSessionTerm(open)
  const { options: sectionOptions } = useSectionOptions(open)
  const classes = useListClasses(undefined, { query: { enabled: open, staleTime: 60_000 } })
  const subjects = useListSubjects(undefined, { query: { enabled: open, staleTime: 60_000 } })
  const campuses = useGetCampuses({ query: { enabled: open, retry: false } })

  const { register, handleSubmit, reset, watch, setValue, formState: { errors, isSubmitting } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      title: '', description: '', assignmentType: 'HOMEWORK', audience: 'CLASS_SECTION',
      classSectionIds: [], studentIds: [], attachmentAssetIds: [],
      academicSessionId: '', assignedDate: new Date().toISOString().slice(0, 10), dueDate: '', allottedMarks: '',
    },
  })
  const audience = watch('audience')
  const selectedSections = watch('classSectionIds') ?? []
  const selectedStudents = watch('studentIds') ?? []
  const attachments = watch('attachmentAssetIds') ?? []

  useEffect(() => {
    if (!open) return
    reset({
      title: item?.title ?? '', description: item?.description ?? '',
      assignmentType: (item?.assignmentType ?? 'HOMEWORK') as Values['assignmentType'],
      audience: (item?.audience ?? 'CLASS_SECTION') as Values['audience'],
      branchId: item?.targets.find((t) => t.targetType === 'BRANCH')?.targetId ?? item?.branchId ?? '',
      classId: item?.targets.find((t) => t.targetType === 'CLASS')?.targetId ?? '',
      subjectId: item?.subjectId ?? item?.targets.find((t) => t.targetType === 'SUBJECT')?.targetId ?? '',
      classSectionIds: item?.targets.filter((t) => t.targetType === 'CLASS_SECTION').map((t) => t.targetId) ?? [],
      studentIds: item?.targets.filter((t) => t.targetType === 'STUDENT').map((t) => t.targetId) ?? [],
      attachmentAssetIds: item?.attachments.map((a) => a.assetId) ?? [],
      academicSessionId: item?.academicSessionId ?? '',
      assignedDate: item?.assignedDate ?? new Date().toISOString().slice(0, 10),
      dueDate: item?.dueDate ?? '', allottedMarks: item?.allottedMarks != null ? String(item.allottedMarks) : '',
    })
  }, [open, item, reset])

  useEffect(() => {
    if (!open || item || !sessionId || watch('academicSessionId')) return
    setValue('academicSessionId', sessionId)
  }, [open, item, sessionId, setValue, watch])

  const submit = handleSubmit(async (values) => {
    const data: AssignmentFormValues = {
      title: values.title, description: values.description, assignmentType: values.assignmentType,
      audience: values.audience, branchId: values.branchId || undefined, classId: values.classId || undefined,
      classSectionIds: (values.classSectionIds ?? []).filter(Boolean),
      subjectId: values.subjectId || undefined, studentIds: (values.studentIds ?? []).filter(Boolean),
      academicSessionId: values.academicSessionId, assignedDate: values.assignedDate,
      dueDate: values.dueDate || undefined,
      allottedMarks: values.allottedMarks?.trim() ? Number(values.allottedMarks) : undefined,
      attachmentAssetIds: values.attachmentAssetIds,
    }
    if (await onSave(data)) onOpenChange(false)
  })

  return (
    <Modal open={open} onOpenChange={onOpenChange} size="lg"
      title={item ? 'Edit draft assignment' : 'New assignment'}
      description="Drafts are private. Publish when the instructions and audience are ready."
      footer={<>
        <Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button>
        <Button form="assignment-form" type="submit" loading={isSubmitting || sessionsLoading}>{item ? 'Save changes' : 'Save draft'}</Button>
      </>}>
      <form id="assignment-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="as-title" label="Title" required error={errors.title?.message}>{(a) => <Input {...a} autoFocus {...register('title')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="as-type" label="Type" required>{(a) => <Select {...a} {...register('assignmentType')}>{ASSIGNMENT_TYPES.map((t) => <option key={t} value={t}>{typeLabel(t)}</option>)}</Select>}</Field>
          <Field id="as-audience" label="Audience" required hint="Type and audience are independent.">{(a) => <Select {...a} {...register('audience')}>{ASSIGNMENT_AUDIENCES.map((t) => <option key={t} value={t}>{audienceLabel(t)}</option>)}</Select>}</Field>
        </div>

        {(audience === 'BRANCH' || audience === 'SCHOOL') && (
          <div className="rounded-lg border border-line p-3">
            {audience === 'SCHOOL' ? (
              <p className="text-sm text-ink-2">Every student in this school. No subject or branch is needed.</p>
            ) : (
              <Field id="as-branch" label="Branch" required>{(a) => <Select {...a} {...register('branchId')}><option value="">Choose a branch…</option>{(campuses.data ?? []).map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}</Select>}</Field>
            )}
          </div>
        )}
        {audience === 'CLASS' && (
          <Field id="as-class" label="Class" required>{(a) => <Select {...a} {...register('classId')}><option value="">Choose a class…</option>{(classes.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</Select>}</Field>
        )}
        {(audience === 'CLASS_SECTION' || audience === 'CLASS_SECTIONS' || audience === 'SUBJECT') && (
          <div className="rounded-lg border border-line p-3">
            <p className="mb-2 text-sm font-medium text-ink">Class section(s)</p>
            {[...selectedSections, ...(selectedSections.length === 0 ? [''] : [])].map((id, index) => (
              <div key={index} className="mt-2 flex items-center gap-2">
                <Select id={`as-section-${index}`} value={id} onChange={(e) => {
                  const next = [...selectedSections]
                  if (next.length === 0) next.push('')
                  next[index] = e.target.value
                  setValue('classSectionIds', next.filter((x, i) => x || i === index))
                }}>
                  <option value="">Choose a section…</option>
                  {sectionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
                </Select>
                {audience !== 'SUBJECT' && id && (
                  <button type="button" aria-label="Remove section" className="rounded p-1 text-ink-3 hover:text-danger"
                    onClick={() => setValue('classSectionIds', selectedSections.filter((_, i) => i !== index))}><X className="h-4 w-4" /></button>
                )}
              </div>
            ))}
            {audience !== 'SUBJECT' && selectedSections.length > 0 && (
              <Button type="button" variant="secondary" size="sm" className="mt-2" onClick={() => setValue('classSectionIds', [...selectedSections, ''])}>
                <Plus className="h-4 w-4" aria-hidden />Add another section
              </Button>
            )}
          </div>
        )}
        {audience === 'SUBJECT' && (
          <Field id="as-subject" label="Subject" required hint="The subject must be taught in the chosen section.">{(a) => <Select {...a} {...register('subjectId')}><option value="">Choose a subject…</option>{(subjects.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}</Select>}</Field>
        )}
        {audience !== 'SUBJECT' && audience !== 'SCHOOL' && (
          <Field id="as-subject-optional" label="Subject (optional)">{(a) => <Select {...a} {...register('subjectId')}><option value="">No specific subject</option>{(subjects.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}</Select>}</Field>
        )}
        {audience === 'STUDENTS' && (
          <div className="rounded-lg border border-line p-3">
            <p className="mb-2 text-sm font-medium text-ink">Individual students</p>
            <StudentPicker value={selectedStudents[selectedStudents.length - 1] ?? ''}
              onChange={(id) => { if (id && !selectedStudents.includes(id)) setValue('studentIds', [...selectedStudents, id]) }} enabled={open} />
            <div className="mt-2 flex flex-wrap gap-2">{selectedStudents.map((id) => (
              <Badge key={id}>{id.slice(0, 8)}
                <button type="button" aria-label="Remove student" onClick={() => setValue('studentIds', selectedStudents.filter((x) => x !== id))}><X className="h-3 w-3" /></button>
              </Badge>
            ))}</div>
          </div>
        )}

        <Field id="as-desc" label="Instructions">{(a) => <Textarea {...a} rows={5} {...register('description')} placeholder="What should the student do?" />}</Field>
        <div className="grid gap-4 sm:grid-cols-3">
          <Field id="as-session" label="Academic session" required error={errors.academicSessionId?.message}>{(a) => <Select {...a} {...register('academicSessionId')}><option value="">Choose…</option>{sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>
          <Field id="as-assigned" label="Assigned date" required error={errors.assignedDate?.message}>{(a) => <Input {...a} type="date" {...register('assignedDate')} />}</Field>
          <Field id="as-due" label="Due date (optional)">{(a) => <Input {...a} type="date" {...register('dueDate')} />}</Field>
        </div>
        <Field id="as-marks" label="Allotted marks (optional)" hint="Leave blank if this assignment is not scored.">{(a) => <Input {...a} type="number" min={0} step="0.5" {...register('allottedMarks')} />}</Field>
        <div>
          <p className="mb-2 text-sm font-medium text-ink">Attachments (optional)</p>
          <AssetPicker value={attachments} onChange={(ids) => setValue('attachmentAssetIds', ids)} />
        </div>
        {has('ASSIGNMENT_PUBLISH') && <p className="text-xs text-ink-3">After saving you can publish from the assignment list.</p>}
      </form>
    </Modal>
  )
}
