import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { getListSubjectsQueryKey, useCreateSubject, useDeleteSubject, useListSubjects, usePatchSubject, useReactivateSubject } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import type { SubjectResponse as Subject } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Field, Input } from '@/components/ui/primitives'
import { ArchivedToggle } from './archived-toggle'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const schema = z.object({ name: z.string().trim().min(1, 'Enter a subject name'), code: z.string().trim().min(1, 'Enter a short code, like MTH') })
type Values = z.infer<typeof schema>

function SubjectDialog({ item, open, onOpenChange }: { item: Subject | null; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateSubject(), patch = usePatchSubject(), run = useRun(), refresh = useRefresh()
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { name: '', code: '' } })
  useEffect(() => { if (open) reset({ name: item?.name ?? '', code: item?.code ?? '' }) }, [open, item, reset])
  const submit = handleSubmit(async (v) => {
    const ok = await run(async () => {
      if (item?.id) await patch.mutateAsync({ subjectId: item.id, data: v }); else await create.mutateAsync({ data: { name: v.name, code: v.code } })
      await refresh(getListSubjectsQueryKey())
    }, item ? 'Subject saved.' : 'Subject created.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="sm" title={item ? 'Edit subject' : 'New subject'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="subject-form" type="submit" loading={isSubmitting}>{item ? 'Save subject' : 'Create subject'}</Button></>}>
      <form id="subject-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-[1fr_8rem]">
          <Field id="sub-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
          <Field id="sub-code" label="Code" required error={errors.code?.message}>{(a) => <Input {...a} className="font-mono uppercase" {...register('code')} />}</Field>
        </div>
      </form>
    </Modal>
  )
}

// The backend asks for the class permission as well as the subject one when creating or editing a subject (see CONTRACT_SYNC.md, Phase 9).
export function SubjectsPage() {
  const { has } = usePermissions()
  const run = useRun(), refresh = useRefresh()
  const [includeArchived, setIncludeArchived] = useState(false)
  const list = useListSubjects({ includeArchived })
  const del = useDeleteSubject()
  const reactivate = useReactivateSubject()
  const [dialog, setDialog] = useState<{ item: Subject | null } | null>(null)
  const [deleting, setDeleting] = useState<Subject | null>(null)
  const rows = [...(list.data ?? [])].sort((a, b) => (a.name ?? '').localeCompare(b.name ?? ''))
  const columns: Column<Subject>[] = [
    { header: 'Subject', primary: true, cell: (s) => <span className="font-medium text-ink">{s.name}</span> },
    { header: 'Code', cell: (s) => <span className="font-mono text-sm">{s.code}</span> },
    { header: 'Status', cell: (s) => <Badge tone={s.isActive === false ? 'warn' : 'ok'}>{s.isActive === false ? 'Archived' : 'Active'}</Badge> },
    { header: '', className: 'w-10 text-right', cell: (s) => <RowMenu label={s.name ?? 'subject'} actions={[
      { label: 'Edit subject', hidden: !(has('SUBJECT_UPDATE') && has('CLASS_UPDATE')) || s.isActive === false, onSelect: () => setDialog({ item: s }) },
      { label: 'Reactivate subject', hidden: !has('SUBJECT_UPDATE') || s.isActive !== false, onSelect: () => void run(async () => { await reactivate.mutateAsync({ subjectId: s.id! }); await refresh(getListSubjectsQueryKey()) }, 'Subject reactivated.') },
      { label: 'Archive subject', danger: true, separatorBefore: true, hidden: !has('SUBJECT_DELETE') || s.isActive === false, onSelect: () => setDeleting(s) },
    ]} /> },
  ]
  return (
    <>
      <PageHeader title="Subjects" description="The subjects your school teaches. Assign them to class sections from Classes & sections." actions={(has('SUBJECT_CREATE') && has('CLASS_CREATE')) ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New subject</Button> : undefined} />
      <div className="flex justify-end">
        <ArchivedToggle checked={includeArchived} onChange={setIncludeArchived} id="subjects-show-archived" />
      </div>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No subjects yet" description="Add the subjects your school teaches." action={(has('SUBJECT_CREATE') && has('CLASS_CREATE')) ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New subject</Button> : undefined} />
        : <DataTable columns={columns} rows={rows} rowKey={(s) => s.id ?? ''} loading={list.isPending} />}
      <SubjectDialog item={dialog?.item ?? null} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} />
      <ConfirmDialog open={!!deleting} onOpenChange={(o) => !o && setDeleting(null)} danger title={`Archive ${deleting?.name}?`} confirmLabel="Archive subject" description="It will be hidden from lists and pickers. Class sections, scores and history that already use it stay as they are."
        onConfirm={async () => { if (deleting?.id) await run(async () => { await del.mutateAsync({ subjectId: deleting.id! }); await refresh(getListSubjectsQueryKey()) }, 'Subject archived.') }} />
    </>
  )
}
